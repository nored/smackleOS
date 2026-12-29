# Verify the pinned board firmware after package installation in both images.
python rotate_check_firmware() {
    import hashlib
    import os
    root = d.getVar("IMAGE_ROOTFS")
    directory = d.getVar("nonarch_base_libdir").lstrip("/") + "/firmware"
    expected = {
        "agdsp.bin": "d0c7e40d090e8ace008ff7acabacaeb19677bce2c634cebda742762507573929",
        "gnssmodem.bin": "3a44bdaaff12aec35d18d1da315d27c3ad27cae0e88cc288a7c4c512ddb174ed",
        "sprd/bt_configure_pskey.ini": "82267aedf0e3e85eb3bccde90b61e2f7ca56fecb4d9081829bb8410023538641",
        "sprd/bt_configure_pskey.xpe.ini": "690652ed67cc1794f52b5b9d2a9d6504d5f4870a7456979069bf37828a723a96",
        "sprd/bt_configure_pskey_aa.ini": "82267aedf0e3e85eb3bccde90b61e2f7ca56fecb4d9081829bb8410023538641",
        "sprd/bt_configure_rf.ini": "0b86cd94f846f7aecdba2ee3f81313b7c9ffb14aa3041574bad85b2a4be95df2",
        "sprd/bt_configure_rf.xpe.ini": "7d02dc10c028c7a1634ce427dacd425fac51e386d28ba3b7edbe92e40ccabf00",
        "sprd/bt_configure_rf_aa.ini": "e8a4c750436fb22395c85d4d207395b642d770c9805d28f57308c7e4fbbb3a94",
        "sprd/wifi_board_config.ini": "f63e11ccd4136fd67d3505f6bdbe920a87598a64ebaa5edc0679e494e5b68d39",
        "sprd/wifi_board_config.xpe.ini": "dc627872b6fb062827d1017fb75178ad67fe2e2c19e58c02d8b05b8f219ce8ee",
        "sprd/wifi_board_config_aa.ini": "91b5954f8bb80df4f3f673d82069dd4de186999cefd39386d7675517489d0b33",
        "wcnmodem.bin": "39abf4bd216a5bec2d39219529322eb4b238856ecdd5f8c31093979ed2366bf2",
    }
    if d.getVar("ROTATE_EARLY_FIRMWARE") == "1":
        # A missing firmware request must be retriable once the real root
        # is online. No radio payload or override may trigger early bring-up.
        for radio in tuple(expected):
            if radio != "agdsp.bin":
                del expected[radio]
        for base, _, files in os.walk(os.path.join(root, directory)):
            for name in files:
                if name.startswith(("wcnmodem.bin", "gnssmodem.bin")) or name.endswith(".ini"):
                    bb.fatal("Radio firmware found in initramfs: " + name)
    # The kernel can request these before and after either root handoff.
    expected["sprd/pm_sys.bin"] = "2a408c4e2721bb57480bf512a8615da70153e62a663f7d3b3681fbc929a37e9d"
    expected["sprd/pm_bootcode.bin"] = "8788afcc77bf80b6fd710bc36b1e58cb6974ea8aeeda3873b71f623e107f864f"
    if d.getVar("ROTATE_DSP_VBC_SHA256"):
        expected["dsp_vbc"] = d.getVar("ROTATE_DSP_VBC_SHA256")
    elif os.path.lexists(os.path.join(root, directory, "dsp_vbc")):
        bb.fatal("Unpinned VBC tuning table in image")
    for name in ("regulatory.db", "regulatory.db.p7s"):
        path = oe.path.realpath(os.path.join(root, directory, name), root)
        if not os.path.isfile(path) or not os.stat(path).st_size:
            bb.fatal("Missing wireless regulatory data " + name)
    for name, sha in expected.items():
        path = oe.path.realpath(os.path.join(root, directory, name), root)
        with open(path, "rb") as stream:
            if hashlib.sha256(stream.read()).hexdigest() != sha:
                bb.fatal("Unexpected firmware contents for " + name)
}
ROOTFS_POSTPROCESS_COMMAND:append = " rotate_check_firmware;"
