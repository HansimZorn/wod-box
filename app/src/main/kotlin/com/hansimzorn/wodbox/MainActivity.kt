package com.hansimzorn.wodbox

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class WodBoxApp : Application() {
    // shortcut: liest 46 KB beim Start im Hauptthread, auslagern, falls der Katalog stark wächst
    val catalog by lazy { parseCatalog(assets.open("wods.json").bufferedReader().use { it.readText() }) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val catalog = (application as WodBoxApp).catalog
        setContent { WodBoxTheme { WodBox(catalog) } }
    }
}

@Composable
fun WodBox(catalog: Catalog) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val open = catalog.wods.find { it.id == openId }

    Surface(Modifier.fillMaxSize()) {
        if (open == null) {
            ListScreen(catalog, listState, onOpen = { openId = it.id })
        } else {
            BackHandler { openId = null }
            DetailScreen(open, catalog.equipment, onBack = { openId = null })
        }
    }
}
