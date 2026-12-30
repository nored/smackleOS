# Gives the ZyperOS sources of a recipe the names of this fork, after its
# patches. See files/rename-upstream.py. The folders that the archives unpack
# to keep their names. A recipe that sets SMACKLE_RENAME_IN to do_configure
# runs the tool there itself.
SMACKLE_RENAME_TOOL = "${SMACKLE_LAYERDIR}/files/rename-upstream.py"
SMACKLE_RENAME_IN ?= "do_patch"

python smackle_unpack_clean() {
    # A second unpack must not find files that were renamed before.
    import glob
    for path in glob.glob(d.getVar("WORKDIR") + "/zyper*"):
        if os.path.isdir(path):
            bb.utils.remove(path, True)
}

python smackle_rename() {
    import glob, importlib.util
    spec = importlib.util.spec_from_file_location("rename_upstream", d.getVar("SMACKLE_RENAME_TOOL"))
    tool = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(tool)
    tops = [p for p in sorted(glob.glob(d.getVar("WORKDIR") + "/zyper*")) if os.path.isdir(p)]
    if not tops:
        bb.fatal("No ZyperOS sources to rename")
    problems = [line for top in tops for line in tool.run(top)]
    if problems:
        bb.fatal("The rename needs a look at the new ZyperOS sources:\n" + "\n".join(problems))
}

python () {
    task = d.getVar("SMACKLE_RENAME_IN")
    d.appendVarFlag("do_unpack", "prefuncs", " smackle_unpack_clean")
    d.appendVarFlag("do_unpack", "file-checksums", " ${SMACKLE_RENAME_TOOL}:True")
    # A change to the task that renames needs fresh sources.
    d.appendVarFlag("do_unpack", "vardeps", " " + task)
    if task == "do_patch":
        d.appendVarFlag(task, "postfuncs", " smackle_rename")
}
