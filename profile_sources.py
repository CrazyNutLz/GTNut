"""Compile optional diagnostic variants from GTNut's own sources, never from mod JARs.

Keep the default hot classes identical to RC.2. The optional copies share the actual
selection, order, fallback and dispatch implementations. Fail the build when any
insertion point is missing or ambiguous. All code generation is offline.
"""
from pathlib import Path


def once(text, anchor, replacement):
    if text.count(anchor) != 1:
        raise ValueError("review GTNut probe anchor: " + anchor)
    return text.replace(anchor, replacement)


def instrument(source: Path, dest: Path):
    def read(name):
        return (source / (name + ".java")).read_text("utf-8")

    def rename(name, symbol, count):
        text = read(name)
        if text.count(symbol) != count:
            raise ValueError("review references to " + symbol + " in " + name)
        return text.replace(symbol, "Trace" + symbol)

    def save(name, text):
        prefix, _, base = name.rpartition("/")
        path = dest / prefix / ("Trace" + base + ".java")
        path.parent.mkdir(exist_ok=True, parents=True)
        if prefix:
            text = once(text, "public abstract class " + base, "public abstract class Trace" + base)
            text = once(text, "package io.github.crazynutlz.gtnut.mixin;",
                        "package io.github.crazynutlz.gtnut.mixin;\n\nimport io.github.crazynutlz.gtnut.Meter;")
        with path.open("x", encoding="utf-8", newline="\n") as out:
            out.write(text)

    # Only the sampled path has a second consumer filter. Ordinary transfers,
    # including ordinary ticks of a diagnostic boot, call RC.2's EnergyTargets.
    name = "mixin/CableMixin"
    s = once(read(name), "        if (!node.mHadVoltage)", """        Meter.Window window = Meter.capture();
        if (window != null && io.github.crazynutlz.gtnut.SampledPower.take(window)) {
            io.github.crazynutlz.gtnut.SampledPower.select(node, voltage, amps, result, window);
            return;
        }
        if (!node.mHadVoltage)""")
    save(name, s)

    name = "EnergyTargets"
    s = rename(name, name, 2)
    s = once(s, "public static boolean wants(ConsumerNode sink) {", """public static boolean wants(ConsumerNode sink, Meter demand) {
        if (demand == Meter.ORIGINAL) return sink.needsEnergy();
        if (demand != null) demand.attempt();""")
    s = once(s, "return ((LiveDemand) sink.mTileEntity).gtnut$needsEnergy();", """if (demand != null && sink.mTileEntity instanceof SampledPower.Demand)
                return ((SampledPower.Demand) sink.mTileEntity).gtnut$measured(demand);
            return ((LiveDemand) sink.mTileEntity).gtnut$needsEnergy();""")
    for method in ("send", "many", "one"):
        tail = ("ConsumerNode target" if method == "one" else "ArrayList<ConsumerNode> sinks")
        anchor = method + "(PowerNode node, " + tail + ", long voltage, long amps)"
        s = once(s, anchor, anchor[:-1] + ", Meter power, Meter demand)")
    s = once(s, "many(node, sinks, voltage, amps);", "many(node, sinks, voltage, amps, power, demand);")
    s = once(s, "one(node, first, (int) voltage, (int) amps);",
             "one(node, first, (int) voltage, (int) amps, power, demand);")
    for arg, n in (("first", 1), ("sink", 2)):
        if s.count("wants(" + arg + ")") != n:
            raise ValueError("review GTNut demand walk")
        s = s.replace("wants(" + arg + ")", "wants(" + arg + ", demand)")
    s = once(s, "\n        return 0;\n", "\n        if (power != null) power.saved(1);\n        return 0;\n")
    s = once(s, "if (first == null) return 0;", "if (first == null) { if (power != null) power.saved(1); return 0; }")
    s = once(s, "if (next == target) return processNodeInject",
             "if (next == target && power != null) power.saved(1);\n                if (next == target) return processNodeInject")
    save(name, s)

    # Keep the original demand method untouched. The second method has the
    # same return expressions and short circuits, with timers only on hits.
    name = "mixin/DemandMixin"
    s = read(name)
    start = "    @Override public final boolean gtnut$needsEnergy() {"
    method = s[s.index(start):s.rindex("\n}")].rstrip()
    method = once(method, start, "    @Override public final boolean gtnut$measured(Meter row) {")
    for check in ("if (mStoredEnergy >=", "return mAcceptedAmperes < 2"):
        method = once(method, check, "long timer = row.hit(Meter.DEMAND);\n"
                      + ("                " if check.startswith("if") else "            ") + check)
    for answer in ("false", "true", "m.maxAmperesIn() > mAcceptedAmperes",
                   "mAcceptedAmperes < 2 && mStoredEnergy < meta.maxEUStore()"):
        before, sep, tail = method.partition("long timer =")
        tail = once(tail, "return " + answer + ";", "return row.answer(timer, " + answer + ");")
        method = before + sep + tail
    s = once(s, "implements LiveDemand {",
             "implements LiveDemand, io.github.crazynutlz.gtnut.SampledPower.Demand {")
    save(name, s[:s.rindex("\n}")] + "\n\n" + method + "\n}\n")

    name = "mixin/MachineSlotsMixin"
    s = once(read(name), "        return new SlotBuffer(storage == null ? 10 : storage.length);", """        int hint = storage == null ? 10 : storage.length;
        Meter row = Meter.current(Meter.SLOTS);
        if (row == null) return new SlotBuffer(hint);
        if (row == Meter.ORIGINAL) return new TIntArrayList();
        if (!row.admit(Meter.SLOTS)) return new SlotBuffer(hint);
        return new io.github.crazynutlz.gtnut.TraceSlotBuffer(hint);""")
    save(name, s)
    name = "SlotBuffer"
    s = rename(name, name, 2)
    # No reference to a measurement window in a list returned to GT. Only
    # the admitted subtype looks up the current owner at export.
    s = once(s, "if (_data != EMPTY) return super.toArray();", """Meter row = Meter.current(Meter.SLOTS);
        if (row == Meter.ORIGINAL) row = null;
        if (row != null) row.attempt();
        if (_data != EMPTY) return super.toArray();
        long timer = row == null ? 0 : row.hit(Meter.SLOTS);""")
    s = once(s, "emit(result, slots);", "emit(result, slots);\n        if (timer != 0) row.finish(timer);")
    save(name, s)

    name = "mixin/RecipeQueryMixin"
    s = once(read(name), "        if (notUnificated", """        Meter row = Meter.current(Meter.RECIPES);
        if (row == Meter.ORIGINAL) return;
        if (row != null) row.attempt();
        if (notUnificated""")
    s = once(s, "        if (items == null)", """        long timer = row == null ? 0 : row.hit(Meter.RECIPES);
        if (items == null)""")
    s = once(s, "        result.setReturnValue(hit);", """        if (timer != 0) row.finish(timer);
        if (row != null && hit != null) row.saved(1);
        result.setReturnValue(hit);""")
    save(name, s)

    name = "IngredientOrder"
    s = rename(name, name, 1)
    s = once(s, "return find(this, positions, value) >= 0;", """long timer = row == null ? 0 : row.hit(Meter.ORDER);
        boolean present = find(this, positions, value) >= 0;
        if (timer != 0) row.finish(timer);
        return present;""")
    s = once(s, "        if (positions == null || !builtIn(value))", """        Meter row = Meter.current(Meter.ORDER);
        if (row == Meter.ORIGINAL) row = null;
        if (row != null) row.attempt();
        if (positions == null || !builtIn(value))""")
    s = once(s, "return Math.min(x < from ? end : x, y < from ? end : y);", """int next = Math.min(x < from ? end : x, y < from ? end : y);
            Meter row = Meter.current(Meter.ORDER);
            if (row != null && row != Meter.ORIGINAL && next > from) row.saved(next - from);
            return next;""")
    save(name, s)
    for part, refs in (("Ingredient", 2), ("LookupBranch", 3), ("LookupFrame", 6), ("LookupIterator", 6)):
        name = "mixin/" + part + "Mixin"
        s = rename(name, "IngredientOrder", refs)
        if part == "Ingredient":
            s = once(s, "        return new TraceIngredientOrder();", """        if (Meter.current(Meter.ORDER) == Meter.ORIGINAL) return new ArrayList<>();
        return new TraceIngredientOrder();""")
        save(name, s)
