"""Offline negative controls for the trial and rollback inventory check."""
from pathlib import Path
import tempfile
import unittest

from check_delta import GROUPS, GT, UNI, HEADER, MARKER, compare, digest, read_catalog


class InventoryTest(unittest.TestCase):
    def setUp(self):
        self.plain = {"mods/gregtech-5.09.54.265.jar": GT, "mods/+unimixins-all-1.7.10-0.3.1.jar": UNI,
                      "plugins/test.jar": "3" * 64, "libraries/demo/synthetic.jar": "4" * 64}
        self.jar = "GTNut-1.0.0-rc.1.jar"
        self.expected = "5" * 64
        self.key = "mods/" + self.jar.casefold()
        self.after = {**self.plain, self.key: self.expected}

    def test_joint(self):
        import check_joint as joint
        old = {**self.plain, **joint.TARGETS, joint.OLD: joint.PRIOR}
        a, b = "1" * 64, "2" * 64
        new = {**self.plain, **joint.TARGETS, joint.GT11: a, joint.AE10: b}
        joint.compare(old, new, a, b)
        with self.assertRaises(ValueError):
            joint.compare(old, new)  # unsealed script
        for k in (*new, joint.OLD, "mods/other.jar"):
            with self.assertRaises(ValueError):
                joint.compare(old, {**new, k: "6" * 64}, a, b)
        for k in ("mods/gtnut-old.jar", "mods/aenut2.jar", "mods/appliedenergistics2-2.jar",
                  "mods/sub/fastutil-2.jar", "mods/other-unimixins-all-0.4.jar", "mods/gregtech-9.jar"):
            with self.assertRaises(ValueError):
                joint.compare({**old, k: "7" * 64}, {**new, k: "7" * 64}, a, b)
        for h in (*joint.TARGETS.values(), a, b, joint.PRIOR):
            with self.assertRaises(ValueError):
                joint.compare({**old, "mods/copy.jar": h}, {**new, "mods/copy.jar": h}, a, b)

    def test_delta(self):
        compare(self.plain, self.after, self.jar, self.expected)
        for key in (self.key, *self.plain, "mods/other.jar", "mods/gtnut-canary.jar"):
            changed = {**self.after, key: "6" * 64}
            with self.assertRaises(ValueError):
                compare(self.plain, changed, self.jar, self.expected)
        for key in ("mods/gregtech-5.09.54.265.jar", "mods/+unimixins-all-1.7.10-0.3.1.jar",
                    "mods/gtnut-old.jar", "mods/gregtech-6.jar", "mods/other-unimixins-all-0.4.0.jar"):
            bad = {**self.plain, key: "6" * 64}
            with self.assertRaises(ValueError):
                compare(bad, {**bad, self.key: self.expected}, self.jar, self.expected)

    def test_parse(self):
        def rows(table):
            return "\n".join([HEADER, *(digest(table, g) for g in GROUPS), MARKER,
                              *(v + " " + k for k, v in sorted(table.items()))]) + "\n"

        raw = rows(self.after)
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "example.txt"
            for encoding in ("utf8", "utf-8-sig", "utf-16"):
                path.write_text(raw, encoding)
                self.assertEqual(read_catalog(path), self.after)
            for text in (raw[:-2], raw.replace("plugins 1", "plugins 2"), raw + raw.splitlines()[-1],
                         rows({**self.after, "mods/../z.jar": UNI}),
                         rows({**self.after, "plugins/dimensionmatrixprobe.jar": GT})):
                path.write_text(text, "utf8")
                with self.assertRaises(ValueError):
                    read_catalog(path)


if __name__ == "__main__":
    unittest.main()
