// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.roborazzi) apply false
  alias(libs.plugins.secrets) apply false
}

tasks.register("rewriteUi") {
    doLast {
        val file = file("app/src/main/java/com/example/plugins/synths/novasynth/ui/NovaSynthUI.kt")
        var text = file.readText()
        val regex = Regex("""var\s+([a-zA-Z0-9_]+)\s+by\s+remember\([^)]+\)\s*\{\s*mutableStateOf\((synth\.getParameterValue\("[^"]+"\)[^)]*)\)\s*\}""")
        text = text.replace(regex, "var $1 = $2")
        val regex2 = Regex("""var\s+m([1-8])\s+by\s+remember\([^)]+\)\s*\{\s*mutableStateOf\(synth\.getParameterValue\("macro_([1-8])"\)\)\s*\}""")
        text = text.replace(regex2, "var m$1 = synth.getParameterValue(\"macro_$2\")")
        
        val regex3 = Regex("""var\s+([a-zA-Z0-9_]+)\s+by\s+remember\([^)]+\)\s*\{\s*mutableFloatStateOf\((synth\.getParameterValue\("[^"]+"\))\)\s*\}""")
        text = text.replace(regex3, "var $1 = $2")
        
        file.writeText(text)
        println("Rewrote UI successfully.")
    }
}