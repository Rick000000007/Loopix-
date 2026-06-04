import re
import os

filepath = "app/src/main/java/com/example/plugins/synths/novasynth/ui/NovaSynthUI.kt"
with open(filepath, "r") as f:
    lines = f.readlines()

new_content = ""
for line in lines:
    new_content += line

new_content = re.sub(r'synth\.syncToNativeEngine\(\)', r'// sync removed to avoid flood', new_content)

with open(filepath, "w") as f:
    f.write(new_content)
print("done")
