SRC_URI += "file://rotate-core-credits.py"
python do_patch:append() {
    import runpy
    credits = runpy.run_path(d.expand("${WORKDIR}/rotate-core-credits.py"))["credits"]
    credits(d.getVar("S"), d.getVar("CORE_ID"))
}
