package com.bdx.texlab.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bdx.texlab.data.MethodQuizQuestion
import com.bdx.texlab.ui.MethodQuizState

/**
 * The five-question test on one method, opened from that method's detail screen.
 *
 * The questions were written by Gemini on the Worker and arrive with their answer key; this screen
 * only collects the answers and grades them, so checking them costs nothing and needs no network.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MethodQuizDialog(
    methodTitle: String,
    quiz: MethodQuizState,
    onDismiss: () -> Unit,
    onAnswer: (Int, String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().imePadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "Close")
                            }
                        },
                        title = {
                            Column {
                                Text("Method test", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = methodTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary,
                            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                },
                bottomBar = {
                    if (!quiz.loading && quiz.error == null && quiz.questions.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (quiz.submitted) {
                                Button(
                                    onClick = onRetry,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Another test")
                                }
                            } else {
                                Button(
                                    onClick = onSubmit,
                                    enabled = quiz.allAnswered,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (quiz.allAnswered) {
                                            "Check answers"
                                        } else {
                                            "Answer all five to check"
                                        },
                                    )
                                }
                            }
                            Text(
                                text = if (quiz.submitted) {
                                    "A new test is another five questions on this method."
                                } else {
                                    "One test counts as one Ask AI question. Your answers stay on this device."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                },
            ) { padding ->
                Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                    when {
                        quiz.loading -> Column(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Writing five questions about this method…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                        }

                        quiz.error != null -> Column(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = quiz.error,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text("Try again")
                            }
                        }

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (quiz.submitted) {
                                item { ResultCard(score = quiz.score, total = quiz.questions.size) }
                            }
                            itemsIndexed(quiz.questions) { index, question ->
                                QuestionCard(
                                    index = index,
                                    question = question,
                                    response = quiz.answers[question.id].orEmpty(),
                                    submitted = quiz.submitted,
                                    correct = quiz.answers[question.id]
                                        ?.let(question::accepts) == true,
                                    onAnswer = { answer -> onAnswer(question.id, answer) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultCard(score: Int, total: Int) {
    val message = when {
        score == total -> "Perfect score. You know this method well."
        score >= total * 0.6 -> "Good result. Review the ones you missed below."
        else -> "Keep practising: read the method again and take another test."
    }
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "You scored $score of $total",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuestionCard(
    index: Int,
    question: MethodQuizQuestion,
    response: String,
    submitted: Boolean,
    correct: Boolean,
    onAnswer: (String) -> Unit,
) {
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Question ${index + 1} of 5 · " +
                    if (question.isChoice) "Multiple choice" else "Short answer",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = question.prompt,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )

            if (question.isChoice) {
                question.options.forEachIndexed { optionIndex, option ->
                    val selected = response.trim().toIntOrNull() == optionIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !submitted) { onAnswer(optionIndex.toString()) }
                            .padding(vertical = 2.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onAnswer(optionIndex.toString()) },
                            enabled = !submitted,
                        )
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = response,
                    onValueChange = { if (it.length <= 200) onAnswer(it) },
                    enabled = !submitted,
                    placeholder = { Text("Your answer") },
                    shape = RoundedCornerShape(14.dp),
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (submitted) {
                Text(
                    text = if (correct) {
                        "Correct"
                    } else {
                        "Not quite · the answer is ${question.correctAnswer}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (correct) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                if (question.explanation.isNotBlank()) {
                    Text(
                        text = question.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
