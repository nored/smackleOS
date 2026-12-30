SRC_URI = "https://github.com/${CORE_REPO}/archive/${SRCREV}.tar.gz;downloadfilename=${CORE_ARCHIVE}"
CORE_ARCHIVE ?= "${BPN}-${SRCREV}.tar.gz"
S = "${WORKDIR}/${@d.getVar('CORE_REPO').split('/')[-1]}-${SRCREV}"
require rotate-make.inc
