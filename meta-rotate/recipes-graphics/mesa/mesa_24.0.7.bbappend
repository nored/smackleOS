# The board kernel registers the display controller as "sprd". The GPU is
# a separate Panfrost render node. Mesa 24 has KMSRO but lacks this alias.
do_patch[postfuncs] += "rotate_mesa_kmsro"
rotate_mesa_kmsro() {
    [ "${MACHINE}" = "rg-rotate" ] || return 0
    dri=${S}/src/gallium/targets/dri
    sed -i "/'rockchip_dri.so',/a\\               'sprd_dri.so'," "$dri/meson.build"
    sed -i '/^DEFINE_LOADER_DRM_ENTRYPOINT(rockchip)$/a DEFINE_LOADER_DRM_ENTRYPOINT(sprd)' "$dri/target.c"
    grep -F "'sprd_dri.so'" "$dri/meson.build"
    grep -Fx 'DEFINE_LOADER_DRM_ENTRYPOINT(sprd)' "$dri/target.c"
}

# Both entries must survive Mesa's install step, including the alias
# selected by the KMS driver on the display fd.
do_install:append:rg-rotate() {
    for driver in sprd_dri.so panfrost_dri.so; do
        test -s ${D}${libdir}/dri/$driver || bbfatal "Missing Mesa driver $driver"
    done
}
