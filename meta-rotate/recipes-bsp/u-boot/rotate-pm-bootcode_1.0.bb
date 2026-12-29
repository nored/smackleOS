SUMMARY = "UMS512 CM4 startup stub from the pinned board U-Boot source"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://Licenses/README;md5=0507cd7da8e7ad6d6701926ec9b84c95"
COMPATIBLE_MACHINE = "^rg-rotate$"
PACKAGE_ARCH = "${MACHINE_ARCH}"
FILESEXTRAPATHS:prepend := "/work/sources:"
SRCREV = "34afab15d051a89ebfc4d2dd1c8cda8e1ce56ea9"
SRC_URI = "file://uboot-${SRCREV}.tar"
S = "${WORKDIR}/uboot"
do_configure[noexec] = "1"
do_compile[noexec] = "1"

# This board stores its CM4 vector and startup instructions as little-endian
# words. Validate against the same 124 bytes in the V1.44 stock loader.
python do_install() {
    import hashlib, os, re, struct
    header = os.path.join(d.getVar("S"), "board/spreadtrum/ums512_1h10/cp_boot.h")
    with open(header, encoding="utf-8") as f:
        arrays = re.findall(r"static\s+u32\s+sp_loader\[\]\s*=\s*\{([^}]*)\}\s*;", f.read())
    if len(arrays) != 1:
        bb.fatal("Missing or ambiguous UMS512 PM bootcode")
    words = [w.strip() for w in arrays[0].strip().rstrip(",").split(",")]
    if len(words) != 31 or not all(re.fullmatch(r"0x[0-9a-fA-F]+", w) for w in words):
        bb.fatal("Unexpected UMS512 PM bootcode array")
    stub = struct.pack("<31I", *(int(w, 16) for w in words))
    if hashlib.sha256(stub).hexdigest() != "8788afcc77bf80b6fd710bc36b1e58cb6974ea8aeeda3873b71f623e107f864f":
        bb.fatal("CM4 startup code differs from the verified V1.44 loader")
    target = d.getVar("D") + d.getVar("nonarch_base_libdir") + "/firmware/sprd"
    os.makedirs(target, exist_ok=True)
    with open(os.path.join(target, "pm_bootcode.bin"), "wb") as f:
        f.write(stub)
    os.chmod(os.path.join(target, "pm_bootcode.bin"), 0o644)
}
FILES:${PN} = "${nonarch_base_libdir}/firmware/sprd/pm_bootcode.bin"
