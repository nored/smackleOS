# Keep timezone.inc's named checksums and layout on the IANA HTTPS endpoint.
SRC_URI = "https://data.iana.org/time-zones/releases/tzcode${PV}.tar.gz;name=tzcode;subdir=tz \
           https://data.iana.org/time-zones/releases/tzdata${PV}.tar.gz;name=tzdata;subdir=tz"
