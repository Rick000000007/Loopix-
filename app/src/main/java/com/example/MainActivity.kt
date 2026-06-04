package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.MyApplicationTheme
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
  private var isEngineStarted = false
  
  private fun startAudioEngineSafely() {
      if (!isEngineStarted) {
          try {
              NativeAudioEngine.startEngine()
              isEngineStarted = true
          } catch(e: Exception) {
              e.printStackTrace()
          } catch(e: Error) {
              e.printStackTrace()
          }
      }
  }

    private var hardwareMidiManager: com.example.midi.HardwareMidiManager? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    
    val prefs = getSharedPreferences("LoopixPerfSettings", android.content.Context.MODE_PRIVATE)
    val isDarkTheme = prefs.getBoolean("isDarkTheme", true)
    com.example.ui.theme.LoopixTheme.updateTheme(isDarkTheme)
    
    val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
    windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    
    try {
        hardwareMidiManager = com.example.midi.HardwareMidiManager(this)
    } catch(e: Exception) {
        e.printStackTrace()
    } catch(e: Error) {
        e.printStackTrace()
    }

    lifecycleScope.launch(Dispatchers.Default) {
        startAudioEngineSafely()
    }

    setContent {
      val engine = remember { com.example.arrangement.ArrangementEngine(this@MainActivity) }
      val pianoRollEngine = remember { com.example.midi.PianoRollEngine(engine) }
      val layoutEngine = remember { com.example.ui.WorkspaceLayoutEngine() }
      val performanceEngine = remember { com.example.performance.PerformanceEngine(engine) }
      val sequencerEngine = remember { com.example.sequencer.StepSequencerEngine().apply { initDefaultKit() } }
      
      val projectEngine = remember { com.example.project.ProjectEngine(this@MainActivity, engine, layoutEngine) }
      
      LaunchedEffect(engine, projectEngine) {
          engine.undoManager.onStateChanged = {
              projectEngine.markDirty()
          }
          engine.project.collect { 
              projectEngine.markDirty()
          }
      }
      val exportEngine = remember { com.example.project.ExportEngine(projectEngine, engine) }
      val masteringEngine = remember { com.example.mastering.MasteringEngine() }

      val project by engine.project.collectAsState()
      val activeTrackId by engine.activeTrackId.collectAsState()
      val activeTrack = remember(activeTrackId, project.tracks) {
          project.tracks.find { it.id == activeTrackId }
      }
      val activeTrackColor = activeTrack?.color ?: com.example.ui.theme.LoopixTheme.colors.brand

      androidx.compose.runtime.CompositionLocalProvider(com.example.utils.LocalUndoManager provides engine.undoManager) {
          MyApplicationTheme(activeTrackColor = activeTrackColor) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
          val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
          DisposableEffect(lifecycleOwner) {
              val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                  if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                      kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                          projectEngine.saveAutosave()
                      }
                  }
              }
              lifecycleOwner.lifecycle.addObserver(observer)
              onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
          }
          
          LaunchedEffect(true) {
              // Wait for native audio to start (since it starts async sometimes)
              delay(500)
              
              val recovered = projectEngine.checkCrashRecovery()
              if (recovered != null) {
                  engine.loadProject(recovered)
                  try {
                      layoutEngine.setCenterMode(com.example.ui.CenterPanelMode.valueOf(recovered.workspaceState.centerMode))
                  } catch (e: Exception) {}
                  if (recovered.workspaceState.rightPanelTrackId != null) {
                      layoutEngine.openRackForTrack(recovered.workspaceState.rightPanelTrackId!!)
                  }
                  if (recovered.workspaceState.isBottomPanelExpanded != layoutEngine.isBottomPanelExpanded.value) {
                      layoutEngine.toggleBottomPanel()
                  }
                  if (recovered.workspaceState.isFullscreenMixer != layoutEngine.isFullscreenMixer.value) {
                      layoutEngine.toggleFullscreenMixer()
                  }
                  projectEngine.markClean()
              }
              
              if (engine.project.value.tracks.isEmpty() && recovered == null) {
                  // Leave project empty for user to create tracks dynamically
              }
              
              // Autosave loop
              while (true) {
                  delay(60000) // 60 seconds
                  val proj = engine.project.value
                  if (proj.tracks.isNotEmpty()) {
                      projectEngine.saveAutosave()
                  }
              }
          }
          
          com.example.ui.DawWorkspace(
              modifier = Modifier.padding(innerPadding),
              arrangementEngine = engine,
              pianoRollEngine = pianoRollEngine,
              layoutEngine = layoutEngine,
              projectEngine = projectEngine,
              exportEngine = exportEngine,
              masteringEngine = masteringEngine,
              performanceEngine = performanceEngine,
              sequencerEngine = sequencerEngine
          )
        }
      }
      }
    }
  }
}

@Composable
fun DspStatsDisplay(modifier: Modifier = Modifier) {
    var cpuLoad by remember { mutableStateOf(0.0f) }
    var latency by remember { mutableStateOf(0.0) }
    var sampleRate by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        NativeAudioEngine.startEngine()
        NativeAudioEngine.createTrack(1)
        // We do not auto-add synths/FX anymore, users add them manually via buttons.
        while(true) {
            cpuLoad = NativeAudioEngine.getCpuLoad() * 100f
            latency = NativeAudioEngine.getLatency()
            sampleRate = NativeAudioEngine.getSampleRate()
            delay(100) // Update UI 10 times a second
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            NativeAudioEngine.stopEngine()
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Loopix DAW Modular Host", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        
        Text("CPU: ${String.format(java.util.Locale.US, "%.1f", cpuLoad)}%  |  Latency: ${String.format(java.util.Locale.US, "%.1f", latency)} ms")
        
        Spacer(Modifier.height(24.dp))
        
        Text("Test Controls", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { NativeAudioEngine.addSynthToTrack(1, 0) }) {
                Text("Add Synth")
            }
            Button(onClick = { NativeAudioEngine.addSynthToTrack(1, 1) }) {
                Text("Add Sampler")
            }
            Button(onClick = { NativeAudioEngine.addFxToTrack(1, 0) }) {
                Text("Add Reverb")
            }
        }
        
        Spacer(Modifier.height(16.dp))
        
        Text("Sampler Tests", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { NativeAudioEngine.loadSample(1, "dummy") }) {
                Text("Load Dummy WAV")
            }
            Button(onClick = { NativeAudioEngine.triggerSample(1, 0f, 0.8f) }) {
                Text("Trigger (C4)")
            }
            Button(onClick = { NativeAudioEngine.triggerSample(1, 12f, 0.8f) }) {
                Text("Trigger (C5)")
            }
        }

        Spacer(Modifier.height(24.dp))
        
        Text("Transport Controls", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { NativeAudioEngine.play() }) {
                Text("Play")
            }
            Button(onClick = { NativeAudioEngine.pause() }) {
                Text("Pause")
            }
            Button(onClick = { NativeAudioEngine.stopPlayback() }) {
                Text("Stop")
            }
            Button(onClick = { NativeAudioEngine.createTestSequence() }) {
                Text("Test Seq")
            }
        }
        
        var bpm by remember { mutableStateOf(120.0f) }
        Text("BPM: ${bpm.toInt()}")
        androidx.compose.material3.Slider(
            value = bpm,
            onValueChange = {
                bpm = it
                NativeAudioEngine.setBpm(it.toDouble())
            },
            valueRange = 40f..240f
        )

        Spacer(Modifier.height(24.dp))
        
        Text("Trigger Notes", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SynthKey(note = 60, label = "C4")
            SynthKey(note = 62, label = "D4")
            SynthKey(note = 64, label = "E4")
            SynthKey(note = 65, label = "F4")
            SynthKey(note = 67, label = "G4")
            SynthKey(note = 69, label = "A4")
            SynthKey(note = 71, label = "B4")
            SynthKey(note = 72, label = "C5")
        }
    }
}

@Composable
fun SynthKey(note: Int, label: String) {
    Button(
        onClick = {},
        modifier = Modifier.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    NativeAudioEngine.noteOn(1, note, 1.0f)
                    tryAwaitRelease()
                    NativeAudioEngine.noteOff(1, note)
                }
            )
        }
    ) {
        Text(label)
    }
}
