"""Compare the original WR-CBE reader and the transformed method on synthetic files."""
from pathlib import Path
import tempfile
from build import OUT, build, dependencies, parser, sha, compile_java
from test_extensions import SRC, run, weave

p = parser()
p.add_argument("--bench", action="store_true")
args = p.parse_args()
wr = args.kit / "mods" / "WR-CBE-1.7.12.jar"
if sha(wr) != "71f52cd25d993bb5523d779461ad0168c7f89ed44181846e368f8a1eaa7ce192":
    raise ValueError("WR-CBE changed, recheck the frequency layout and reader before testing")
deps = dict(dependencies(args), wr=wr.resolve())
jar = build(args)
target = "codechicken.wirelessredstone.core.SaveManager"
with tempfile.TemporaryDirectory(dir=OUT) as folder:
    tmp = Path(folder)
    cp = weave(tmp, jar, deps, args.kit, "wr", {target: "FrequencyReadMixin"})
    compile_java(tmp, [SRC / "FrequencyChecks.java"], cp, release=17)
    run(tmp, cp, "FrequencyChecks", deps["wr"], str(args.bench).lower())
