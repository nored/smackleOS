"""Extract only the unaltered SD U-Boot from the locally supplied Armbian archive."""
import lzma
from pathlib import Path
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]/"quality"))
import armbian


def extract(source, dest):
    armbian.validate_xz(source, 320518044, armbian.SD_XZ)
    with lzma.open(source) as src:
        armbian.check_gpt(src.read(armbian.MIB))
        slot = src.read(16 * armbian.MIB)
    binary = slot[:574464]
    armbian.check_payload(binary, armbian.UBOOT, 573952)
    if len(slot) != 16 * armbian.MIB or any(slot[len(binary):]):
        raise ValueError("unexpected data in SD loader slot")
    with dest.open("xb") as f:
        f.write(binary)


if __name__ == "__main__":
    extract(Path(sys.argv[1]), Path(sys.argv[2]))
