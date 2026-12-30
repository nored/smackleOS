# Keep the locked Poky 2026f checksums, matching the smackleOS zoneinfo pin.
DEFAULT_TIMEZONE = "Etc/UTC"
ZIC_FMT = "fat"
require rotate-tz.inc
INSTALL_TIMEZONE_FILE = "1"

# The reference zoneinfo package includes every table in the release.
do_install:append() {
    install -m 0644 ${S}/zonenow.tab ${D}${datadir}/zoneinfo/
}
FILES:tzdata-core:append = " ${datadir}/zoneinfo/zonenow.tab"
