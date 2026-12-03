"""The website's live preview (web/src/lib/calc.ts) must give exactly the same numbers as the
server (app/calc.py). Skipped if Node or the web dependencies are not installed."""
import json
import random
import shutil
import subprocess
from pathlib import Path
from types import SimpleNamespace

import pytest

from app.calc import calculate

WEB = Path(__file__).resolve().parents[2] / "web"
ESBUILD = WEB / "node_modules" / ".bin" / "esbuild"


def _settings(i: int) -> dict:
    rnd = random.Random(i)
    return {
        "rate_unit_kg": rnd.choice([1, 10, 50, 90, 100]),
        "min_weight_kg": rnd.choice([None, 10]),
        "max_weight_kg": rnd.choice([None, 500]),
        "commission_pct": rnd.choice([0, 1.5, 2, 2.25]),
        "user_fee_pct": rnd.choice([0, 0.5, 1]),
        "gst_enabled": rnd.random() < 0.5,
        "gst_rate_pct": rnd.choice([0, 5, 12, 18]),
        "deduction_enabled": rnd.random() < 0.7,
        "roundoff_enabled": rnd.random() < 0.7,
        "hamali_enabled": rnd.random() < 0.5,
        "hamali_rate_per_bag": rnd.choice([5, 12.5, 20]),
        "deduction_rules": [
            {"min_kg": 0, "max_kg": 50, "deduct_kg": rnd.choice([0.5, 1])},
            {"min_kg": 50.01, "max_kg": 500, "deduct_kg": rnd.choice([1.5, 2])},
        ],
        "roundoff_bands": rnd.choice([
            [{"from_decimal": 0, "to_decimal": 0.5, "target": 0}, {"from_decimal": 0.51, "to_decimal": 1, "target": 1}],
            [{"from_decimal": 0, "to_decimal": 0.25, "target": 0}, {"from_decimal": 0.26, "to_decimal": 0.75, "target": 0.5},
             {"from_decimal": 0.76, "to_decimal": 1, "target": 1}],
        ]),
    }


@pytest.mark.skipif(not shutil.which("node") or not ESBUILD.exists(), reason="node / web deps not installed")
def test_web_and_server_calculations_match(tmp_path):
    bundle = tmp_path / "calc.mjs"
    subprocess.run([str(ESBUILD), str(WEB / "src/lib/calc.ts"), "--format=esm", f"--outfile={bundle}"],
                   check=True, capture_output=True)
    cases = []
    rnd = random.Random(42)
    for i in range(300):
        cases.append({"s": _settings(i), "w": round(rnd.uniform(1, 600), 2), "r": rnd.choice([100, 999, 1234.5, 2500]),
                      "b": rnd.randint(0, 20)})
    runner = tmp_path / "run.mjs"
    runner.write_text(
        f"import {{ calculate }} from '{bundle.as_posix()}';\n"
        f"const cases = {json.dumps(cases)};\n"
        "console.log(JSON.stringify(cases.map(c => calculate(c.s, c.w, c.r, c.b))));\n"
    )
    out = json.loads(subprocess.run(["node", str(runner)], check=True, capture_output=True, text=True).stdout)
    keys = ["gross_weight_kg", "deducted_kg", "net_weight_kg", "final_weight_kg", "goods_value", "commission",
            "user_fee", "gst", "hamali", "weight_outlier"]
    for case, js in zip(cases, out):
        s = case["s"]
        obj = SimpleNamespace(**{**s,
                                 "deduction_rules": [SimpleNamespace(**r) for r in s["deduction_rules"]],
                                 "roundoff_bands": [SimpleNamespace(**b) for b in s["roundoff_bands"]]})
        py = calculate(obj, case["w"], case["r"], case["b"])
        for k in keys:
            assert py[k] == pytest.approx(js[k], abs=0.011), (k, case, py, js)
