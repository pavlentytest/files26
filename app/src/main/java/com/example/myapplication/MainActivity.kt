package com.example.myapplication

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.myapplication.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                DiaryScreen()
            }
        }
    }
}

class DiaryViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DiaryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return DiaryViewModel(context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

data class DiaryEntry(
    val fileName: String,
    val title: String?,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Composable
fun DiaryScreen(viewModel: DiaryViewModel = viewModel(
    factory = DiaryViewModelFactory(LocalContext.current)
)) {

    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "list") {
        composable("list") {
            DiaryListScreen(viewModel, navController)
        }
        composable("edit/{fileName}") { backStackEntry ->
            val fileName = backStackEntry.arguments?.getString("fileName") ?: ""
            EditEntryScreen(viewModel, fileName, navController)
        }
        composable("new") {
            EditEntryScreen(viewModel, null, navController)
        }
    }
}


class DiaryViewModel(val context: Context) : ViewModel() {

    private val _entries = MutableStateFlow<List<DiaryEntry>>(emptyList())
    val entries: StateFlow<List<DiaryEntry>> = _entries.asStateFlow()

    init {
        loadAllEntriesOnce()
    }

    private fun loadAllEntriesOnce() {
        viewModelScope.launch(Dispatchers.IO) {
            val files = context.filesDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".txt") }
                ?.sortedByDescending { it.lastModified() }

            val loaded = files?.map { file ->
                val content = file.readText()
                val title = if (file.name.contains("_")) {
                    file.name.substringAfter("_").removeSuffix(".txt")
                } else null

                DiaryEntry(
                    fileName = file.name,
                    title = title,
                    content = content,
                    timestamp = file.lastModified()
                )
            }

            if (loaded != null) {
                _entries.value = loaded
            }
        }
    }


    fun saveEntry(fileName: String?, title: String?, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val finalFileName: String
            if (fileName == null) {
                val timestamp = System.currentTimeMillis()
                val safeTitle = title?.take(30)?.replace("[^a-zA-Z0-9а-яА-Я ]".toRegex(), "_") ?: ""
                finalFileName = "entry_${timestamp}${if (safeTitle.isNotBlank()) "_$safeTitle" else ""}.txt"
            } else {
                finalFileName = fileName
            }
            val file = File(context.filesDir, finalFileName)
            file.writeText(content)
            val newEntry = DiaryEntry(
                fileName = finalFileName,
                title = title.takeIf { it?.isNotBlank() == true },
                content = content,
                timestamp = file.lastModified()
            )

            _entries.update { currentList ->
                if (fileName == null) {
                    listOf(newEntry) + currentList.filter { it.fileName != finalFileName }
                } else {
                    currentList.map { if (it.fileName == finalFileName) newEntry else it }
                }
            }
        }
    }

    fun deleteEntry(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(context.filesDir, fileName)
            if (file.exists()) {
                file.delete()
            }
            _entries.update { current ->
                current.filter { it.fileName != fileName }
            }
        }
    }
}