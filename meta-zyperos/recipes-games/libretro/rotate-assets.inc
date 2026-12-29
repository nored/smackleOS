# Match the tree digest in the pinned source scripts before installing
# engine data. Install under the final path, avoiding a first-launch copy.
FILES:${PN} += "/mnt/SDCARD/Bios/${DATA_FOLDER}"
do_install:append() {
    dest="${D}/mnt/SDCARD/Bios/${DATA_FOLDER}"
    cd "${DATA_SOURCE}"
    find . -type f ! -name .git | LC_ALL=C sort > ${T}/asset.paths
    test -s ${T}/asset.paths
    while IFS= read -r item; do
        sha256sum "$item"
        install -Dm0644 "$item" "$dest/$item"
    done < ${T}/asset.paths > ${T}/asset.hashes
    echo "${DATA_SHA}  ${T}/asset.hashes" | sha256sum -c -
    echo "${SRCREV}" > "$dest/.pin"
}
