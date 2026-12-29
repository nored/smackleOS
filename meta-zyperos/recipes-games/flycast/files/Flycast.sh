#!/bin/bash
# SPDX-License-Identifier: MIT
# launch.sh owns portkeys, the display, process group and ALSA routing.
set -eu
fail() { echo "Flycast: $*" >&2; exit 1; }
[[ $# == 1 && $1 == /* && -f $1 && -r $1 && -s $1 ]] || fail 'expected one readable disc'
shopt -s nocasematch
case "$1" in
    *.chd|*.cdi|*.gdi|*.cue) ;;
    *) fail 'unsupported disc format' ;;
esac
bios=${BIOS_PATH:?}/dc
valid_size() {
    [[ -f $1 && -r $1 ]] || return 1
    local bytes
    bytes=$(wc -c <"$1") || return 1
    [[ $bytes -eq $2 ]]
}
valid_size "$bios/dc_boot.bin" 2097152 || fail 'expected a 2 MiB dc_boot.bin'
export XDG_DATA_HOME=${SAVES_PATH:?}
export XDG_CONFIG_HOME=${USERDATA_PATH:?}/.config
data=$XDG_DATA_HOME/flycast
mkdir -p "$data" "$XDG_CONFIG_HOME/flycast"
[[ ! -L $data && ! $data -ef $bios ]] || fail 'shared Dreamcast save directory'
flash=$data/dc_nvmem.bin
[[ ! -L $flash && ! $flash -ef $bios/dc_nvmem.bin ]] || fail 'shared Dreamcast flash'
if [[ -e $flash ]]; then
    valid_size "$flash" 131072 && [[ -w $flash ]] || fail 'invalid or unwritable Dreamcast flash'
fi
for slot in "$data"/vmu_save_*.bin; do
    [[ ! -L $slot && ! $slot -ef $bios/${slot##*/} ]] || fail 'shared Dreamcast VMU'
done
# A general BIOS search directory also exposes the libretro VMU. Give
# only the flash loader a BIOS path. Never import in the other direction.
unset FLYCAST_HOME FLYCAST_BIOS_PATH
exec /usr/bin/flycast \
    -config "config:Dreamcast.BiosPath=$bios" \
    -config "config:Dreamcast.VMUPath=$XDG_DATA_HOME/flycast" \
    -config config:PerGameVmu=no -config config:UseReios=no \
    -config config:Dynarec.Enabled=yes -config config:rend.Resolution=240 \
    -config window:fullscreen=yes -config audio:backend=alsa \
    -config alsa:device=default -config config:UploadCrashLogs=no "$1"
