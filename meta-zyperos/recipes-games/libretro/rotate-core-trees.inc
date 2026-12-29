# Codeload leaves empty gitlink directories. Never overlay real content.
python do_unpack:append() {
    from pathlib import Path
    work = Path(d.getVar("WORKDIR"))
    for entry in d.getVar("CORE_TREES").split():
        name, relative = entry.split(":")
        dest = Path(d.getVar("S")) / relative
        dest.parent.mkdir(parents=True, exist_ok=True)
        if dest.exists():
            dest.rmdir()
        (work / name).rename(dest)
}
