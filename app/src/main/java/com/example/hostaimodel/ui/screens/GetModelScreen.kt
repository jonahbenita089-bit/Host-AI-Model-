package com.example.hostaimodel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class ModelRepo(
    val name: String,
    val url: String,
    val description: String,
    val count: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GetModelScreen(
    onBack: () -> Unit,
    onRepoSelected: (String, String) -> Unit
) {
    val repos = remember {
        listOf(
            ModelRepo("Hugging Face", "https://huggingface.co/models", "The world's largest AI model hub", "500,000+ models"),
            ModelRepo("ModelScope", "https://modelscope.cn/models", "Alibaba's AI model platform", "100,000+ models"),
            ModelRepo("TensorFlow Hub", "https://tfhub.dev", "Google's TensorFlow model repository", "Official hub"),
            ModelRepo("PyTorch Hub", "https://pytorch.org/hub", "PyTorch's official model zoo", "Model zoo"),
            ModelRepo("OpenAI Models", "https://platform.openai.com/docs/models", "OpenAI's model reference & specs", "GPT & Whisper"),
            ModelRepo("GitHub AI Models", "https://github.com/topics/ai-models", "Open-source AI models on GitHub", "Open source"),
            ModelRepo("Kaggle Models", "https://www.kaggle.com/models", "Kaggle's pretrained model repository", "Dataset & models"),
            ModelRepo("Replicate", "https://replicate.com/explore", "Open-source models packaged for cloud", "Cloud API"),
            ModelRepo("Civitai", "https://civitai.com/models", "AI models for image generation", "Stable Diffusion"),
            ModelRepo("Ollama Library", "https://ollama.com/library", "Open weights LLM library", "Llama / Mistral / Gemma"),
            ModelRepo("LlamaIndex Hub", "https://llamahub.ai", "LLM application tools and loaders", "Connectors"),
            ModelRepo("Gradio Spaces", "https://huggingface.co/spaces", "Interactive AI model demos", "Demos & apps")
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    val filteredRepos = remember(searchQuery, repos) {
        if (searchQuery.isBlank()) repos
        else repos.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Get AI Model Repositories") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("get_model_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search repositories") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("repo_search_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredRepos, key = { it.name }) { repo ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRepoSelected(repo.name, repo.url) }
                            .testTag("repo_card_${repo.name.lowercase().replace(" ", "_")}"),
                        shape = RoundedCornerShape(14.dp),
                        elevation = CardDefaults.cardElevation(2.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = repo.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = repo.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = repo.count,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Open ${repo.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
