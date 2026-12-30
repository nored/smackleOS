# SPDX-License-Identifier: MIT
"""Review generated DS build commands and GCC 13.3 diagnostics in BitBake."""
import json
from pathlib import Path
import re
import shlex
import sys

PREFIX = 'src#core#CMakeFiles#dsperate_core.dir#'
# No counter file in the pinned profile. Data-only and unlinked objects
# need not emit a missing-profile diagnostic.
WITHOUT_COUNTERS = {'bios/freebios_data.cpp', 'slot2/compat.cpp',
                    'cart/miniz/miniz.c', 'cart/miniz/miniz_tdef.c'}
RASTER = {'draw_bg_extended', 'band_count'}
# GCC 13.5 and its libstdc++ lay out exception cleanup differently from the
# 13.3 that wrote the profile. That touches code outside the emulation loop:
# constructors, destructors, save states, DSi storage, ROM and cheat loading,
# and one-time renderer setup. A mismatch anywhere else still stops the build.
COLD = re.compile(r"function 'ds::(?:"
                  r"(?:\w+::)*(\w+)::~?\1\(|"
                  r"NDS::(?:load_state|save_state|setup_direct_boot_dsi)\(|"
                  r"io::(?:FatVolume|NandFs|DsiConsoleFiles)::\w+\(|"
                  r"io::(?:build_synthetic_nand|file_is_dsiware|zip_is_dsiware|find_signed_tmd|"
                  r"make_dsi_console_files|make_dsi_save|nand_install_title|read_dsiware)\(|"
                  r"cart::RomSource::patch\(|cheat::(?:Database::open|load_analog_for_header)\(|"
                  r"gpu::gl::Lean::Impl::warm\(|gpu::vk::Device::create\(|"
                  r"prof::frame_breakdown\()")


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def inventory(source):
    profile = source/'DSperate/pgo/aarch64'
    files = list(profile.glob('*.gcda'))
    require(len(files) == 110, 'profile archive size')
    for path in files:
        with path.open('rb') as stream:
            require(stream.read(8) == b'adcg*33B', 'wrong GCC counter format')
    names = {p.name[len(PREFIX):-5].replace('#', '/') for p in files if p.name.startswith(PREFIX)}
    require(len(names) == 71 and not names.intersection(WITHOUT_COUNTERS), 'core counter set')
    return names | WITHOUT_COUNTERS


def commands(stage, source, build, tools, root):
    engine = stage == 'dsperate'
    folder = build/stage
    base = source/'DSperate/src/core' if engine else source
    expected = inventory(source) if engine else {'src/libretro.cpp'}
    target = 'src/core/CMakeFiles/dsperate_core.dir/' if engine else 'CMakeFiles/dsperate_libretro.dir/'
    seen = set()
    for row in json.loads((folder/'compile_commands.json').read_text()):
        args = shlex.split(row['command'])
        output = args[args.index('-o')+1]
        directory = Path(row['directory'])
        obj = (directory/output).resolve().relative_to(folder.resolve()).as_posix()
        if not obj.startswith(target):
            continue  # CMake also emits commands for unbuilt frontend libraries.
        # GCC 13.3 coverage_init only applies the profile prefix to a
        # relative output name. Resolving to the same file is insufficient.
        require(directory == folder and output == obj, 'unexpected DS output path')
        file = (directory/row['file']).resolve().relative_to(base.resolve()).as_posix()
        require(file not in seen and obj == target+file+'.o', 'unexpected DS object '+obj)
        seen.add(file)
        compiler = tools + ('gcc' if file.endswith('.c') else 'g++')
        require(args[0] == compiler, 'wrong compiler for '+file)
        require([a for a in args if a.startswith('--sysroot')] == ['--sysroot='+str(root)],
                'wrong target sysroot for '+file)
        required = {'-fPIC', '-DNDEBUG', '-DDSPERATE_NEON=1', '-DDSPERATE_JIT=1'}
        if engine:
            required.update({'-fprofile-use='+str(source/'DSperate/pgo/aarch64'),
                             '-fprofile-prefix-path='+str(folder), '-fprofile-correction',
                             '-fno-semantic-interposition', '-DDSPERATE_GLES=1',
                             '-DDSPERATE_VULKAN=1', '-Wno-error=coverage-mismatch'})
            for prefix in ('-fprofile-use', '-fprofile-prefix-path='):
                require(sum(a.startswith(prefix) for a in args) == 1, 'profile override for '+file)
        else:
            require(not any(a.startswith('-fprofile') for a in args), 'PGO applied to wrapper')
        require(required.issubset(args), 'DS flags missing for '+file)
        require(not any(a.startswith(('-Wno-missing-profile', '-Wno-coverage-mismatch',
                                      '-mcpu=', '-mtune=', '-march=', '-fno-profile-use',
                                      '-fno-pic', '-fno-PIC', '-fsemantic-interposition',
                                      '-UDSPERATE_', '-fprofile-generate')) for a in args),
                'conflicting DS options for '+file)
        opts = [a for a in args if a.startswith('-O')]
        require(opts and opts[-1] == ('-O3' if engine else '-O2'), 'optimization for '+file)
        lto = [a != '-fno-lto' for a in args if a == '-fno-lto' or a.startswith('-flto')]
        require(lto and lto[-1] == (file != 'gpu/pow_compat.c'), 'LTO for '+file)
        for directory in (source, build):
            for flag in ('-fdebug-prefix-map=', '-fmacro-prefix-map='):
                require(any(a.startswith(flag+str(directory)+'=') for a in args), 'missing path map for '+file)
    require(seen == expected, 'DS object set differs '+str(sorted(seen ^ expected)))
    print('DS verified', len(seen), stage, 'compile commands')


def diagnostics(log):
    missing, functions = set(), set()
    absent = cold = 0
    for line in log.splitlines():
        if 'warning:' not in line and 'error:' not in line:
            continue
        if 'profile count data file not found' in line:
            matches = [name for name in WITHOUT_COUNTERS if PREFIX+name.replace('/', '#')+'.gcda' in line]
            require(len(matches) == 1 and matches[0] not in missing, 'unexpected missing DS counter')
            missing.add(matches[0])
        elif 'does not match its profile data' in line:
            if COLD.search(line):
                cold += 1
                continue
            # GCC reports a change in count and a change in control flow separately.
            matches = [name for name in RASTER if re.search(r'\b'+name+r'\b', line)]
            require(len(matches) == 1, 'unexpected DS function mismatch '+line[-300:])
            functions.add(matches[0])
        elif 'source locations for function' in line:
            continue  # GCC retains the counts when only the location differs.
        elif 'profile for function' in line and 'not found in profile data' in line:
            # GCC also emits this for weak or unchosen functions. Preserve these
            # diagnostics separately for review, outside the two upstream counts.
            absent += 1
        elif re.search(r'gcda|gcov data|profile data|profile prefix|profile .*version|different version|'
                       r'corrupted profile|coverage-mismatch|missing-profile|profile-prefix-path', line, re.I):
            raise ValueError('unrecognized DS profile diagnostic')
    # Every missing file is one of the named ones above, each at most once.
    require(functions <= RASTER, 'DS PGO drift')
    print('DS missing objects', sorted(missing), 'changed functions', sorted(functions),
          'cold function mismatches', cold, 'function profiles to review', absent)


def archive(log, tools):
    for tool in ('gcc-ar', 'gcc-ranlib'):
        require(any(tools+tool in line.replace('"', '').split() and 'libdsperate_core.a' in line
                    for line in log.splitlines()), 'no private '+tool+' in engine build')


def link(log, libexec, runtime, root):
    lines = log.splitlines()
    calls = [shlex.split(line) for line in lines if '/collect2 ' in line and ' -plugin ' in line]
    require(len(calls) == 1, 'expected one DS linker invocation')
    args = calls[0]
    for name, value in [('collect2', args[0]), ('liblto_plugin.so', args[args.index('-plugin')+1]),
                        ('lto-wrapper', next((a.split('=', 1)[1] for a in args
                                              if a.startswith('-plugin-opt=') and a.endswith('/lto-wrapper')), ''))]:
        require(Path(value).resolve(strict=True) == (libexec/name).resolve(strict=True),
                'foreign '+name)
    # ld -t prints each selected input on its own line. Resolve relative
    # components from GCC's relocated paths and reject foreign duplicates.
    for name in ('crtbeginS.o', 'crtendS.o', 'libgcc.a', 'libstdc++.so'):
        paths = {Path(line.strip()).resolve(strict=True) for line in lines
                 if line.strip().startswith('/') and line.strip().endswith('/'+name) and ' ' not in line.strip()}
        want = runtime.parents[1]/name if name == 'libstdc++.so' else runtime/name
        expected = want.resolve(strict=True)
        require(root.resolve() in expected.parents and paths == {expected}, 'incorrect DS link input '+name)
    print('DS link verified private GCC helpers and target runtime')


def main(stage, source, build, temp, tools, libexec, runtime, root):
    source, build, temp, libexec, runtime, root = map(Path, (source, build, temp, libexec, runtime, root))
    if stage in ('dsperate', 'lr'):
        commands(stage, source, build, tools, root)
    elif stage == 'profile':
        log = (temp/'dsperate-engine.log').read_text()
        diagnostics(log)
        archive(log, tools)
    elif stage == 'link':
        link((temp/'dsperate-link.log').read_text(), libexec, runtime, root)
    else:
        raise ValueError('unknown DS review stage')


if __name__ == '__main__':
    main(*sys.argv[1:])
