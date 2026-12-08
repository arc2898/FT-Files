package com.ftfiles.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.ftfiles.app.ui.FtFilesRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as FtFilesApplication).graph
        setContent {
            // FtTheme (driven by persisted settings) is applied in FtFilesRoot.
            Surface(modifier = Modifier.fillMaxSize()) {
                FtFilesRoot(graph = graph)
            }
        }
    }
}
