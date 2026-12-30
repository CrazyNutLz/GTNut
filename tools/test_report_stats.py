"""Test the offline analyzer on invented summaries. No access to server files."""
import contextlib
import csv
import io
from pathlib import Path
from tempfile import TemporaryDirectory

from report_stats import COLUMNS, NAMES, read_files, report


def example(folder, suffix, tick, original, count=100, session=101):
    path = folder / f"stats-v1{suffix}.csv"
    with path.open("w", newline="", encoding="ascii") as stream:
        out = csv.writer(stream)
        out.writerow(COLUMNS)
        for feature in NAMES:
            n = count if feature == "all" else 0
            out.writerow(["1.0.0-rc.3", session, 100000 + tick, tick, 1200, 16, "true", feature,
                          "true", 10, 8, 4, 2, 100, 0, n, original*n*1000000, 2*n*1000000,
                          n if original > 2 else 0, (original-2)**2*n, 0])
    return path


def render(folder):
    stream = io.StringIO()
    with contextlib.redirect_stdout(stream):
        report(read_files(folder))
    return stream.getvalue()


if __name__ == "__main__":
    with TemporaryDirectory() as tmp:
        folder = Path(tmp)
        example(folder, ".3", 1200, 40)
        example(folder, ".2", 2400, 3)
        example(folder, ".1", 3600, 1, session=102)
        path = example(folder, "", 4800, 2, 0, session=103)
        text = render(folder)
        assert "80.00%" in text and "50.0 ns" in text
        assert "+1.000 ms" in text and "-1.000 ms" in text and "样本不足" in text
        assert text.count("100 对") == 2 and "38.000" not in text
        blob = path.read_bytes()
        path.write_bytes(blob.replace(b"1.0.0-rc.3", b"1.2.0-rc.1"))
        assert any(k[0] == "1.2.0-rc.1" for k in read_files(folder))
        path.write_bytes(blob.replace(b"1.0.0-rc.3", b"1.3.0-rc.1"))
        assert any(k[0] == "1.3.0-rc.1" for k in read_files(folder))
        path.write_bytes(blob.replace(b"1.0.0-rc.3", b"1.4.0-rc.1"))
        try:
            read_files(folder)
            raise AssertionError("accepted an unreviewed version")
        except ValueError:
            pass
        path.write_bytes(blob[:-15])
        try:
            render(folder)
            raise AssertionError("accepted partial window")
        except ValueError:
            pass
        example(folder, "", 2400, 3)
        try:
            render(folder)
            raise AssertionError("accepted duplicate window")
        except ValueError:
            pass
        print("PASS rates, timing, signed estimates, small samples, sessions, truncated and duplicate records")
