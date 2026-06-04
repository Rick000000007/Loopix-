import re

filepath = "app/src/main/java/com/example/plugins/synths/novasynth/ui/NovaSynthUI.kt"
with open(filepath, "r") as f:
    text = f.read()

# We will replace `RotaryKnob(` with `SynthKnob(synth, paramKey, `
# But we need to know WHICH paramKey matches WHICH variable.
regex = r'var\s+([a-zA-Z0-9_]+)\s+by\s+remember\(trackId\)\s*\{\s*mutableStateOf\(synth\.getParameterValue\("([^"]+)"\)(?:\s*>\s*0\.5f|\.toInt\(\))?\)\s*\}'
matches = re.findall(regex, text)

var_to_key = {}
for var_name, key in matches:
    var_to_key[var_name] = key

print(f"Mapped {len(var_to_key)} variables")
for k, v in var_to_key.items():
    print(f"{k} -> {v}")
