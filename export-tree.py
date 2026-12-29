"""Export selected blobs only, even when the local clone is partial."""
import io
import subprocess as sp
import sys
import tarfile

src, rev, prefix, *paths = sys.argv[1:]
git = ["git", "-C", src]
entries = sp.check_output(git + ["ls-tree", "-rz", rev, "--", *paths])
stamp = int(sp.check_output(git + ["show", "-s", "--format=%ct", rev]))
with sp.Popen(git + ["cat-file", "--batch"], stdin=sp.PIPE, stdout=sp.PIPE) as p, \
     tarfile.open(fileobj=sys.stdout.buffer, mode="w|", pax_headers={"comment": rev}) as tar:
    for entry in entries.split(b"\0")[:-1]:
        meta, name = entry.split(b"\t", 1)
        mode, kind, oid = meta.split()
        assert kind == b"blob" and mode in (b"100644", b"100755")
        p.stdin.write(oid + b"\n")
        p.stdin.flush()
        actual, kind, size = p.stdout.readline().split()
        assert actual == oid and kind == b"blob"
        item = tarfile.TarInfo(prefix + "/" + name.decode())
        item.mtime, item.size, item.mode = stamp, int(size), int(mode, 8) & 0o777
        tar.addfile(item, io.BytesIO(p.stdout.read(item.size)))
        assert p.stdout.read(1) == b"\n"
    p.stdin.close()
    assert p.wait() == 0
