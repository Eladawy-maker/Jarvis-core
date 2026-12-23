package com.jarvis.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The first-aid reference: thirteen cases, the emergency number first, then the
 * steps and the "do not"s, with the source at the bottom of each case.
 */
class FirstAidActivity : ComponentActivity() {

    companion object {

        const val EXTRA_CASE_ID = "com.jarvis.ai.EXTRA_FIRST_AID_CASE"
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        val startId = intent?.getStringExtra(EXTRA_CASE_ID)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black
                ) {
                    FirstAidScreen(startId)
                }
            }
        }
    }
}

private val FaGold = Color(0xFFFFC169)
private val FaIce = Color(0xFFD9F6FF)
private val FaSteel = Color(0xFF2E7C96)
private val FaRed = Color(0xFFFF6B6B)

@Composable
private fun FirstAidScreen(startId: String?) {

    var selected by remember { mutableStateOf(startId?.let { FirstAid.byId(it) }) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF02070C))
    ) {

        Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {

            Text(
                text = "الإسعافات الأولية",
                color = FaGold,
                fontSize = 18.sp,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "طوارئ مصر: إسعاف " + FirstAid.EMERGENCY +
                    " · مطافي 180 · شرطة 122",
                color = FaRed,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(12.dp))

            val current = selected

            if (current == null) {

                LazyColumn(modifier = Modifier.fillMaxSize()) {

                    items(FirstAid.cases) { case ->

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selected = case }
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Text(
                                text = case.title,
                                color = FaIce,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace
                            )

                            Text(
                                text = "›",
                                color = FaGold,
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

            } else {

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {

                    Text(
                        text = "‹ كل الحالات",
                        color = FaSteel,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clickable { selected = null }
                            .padding(vertical = 6.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = current.title,
                        color = FaGold,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "امتى تتصل بـ" + FirstAid.EMERGENCY,
                        color = FaRed,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = current.callEmergency,
                        color = FaIce,
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "الخطوات",
                        color = FaGold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    current.steps.forEachIndexed { index, step ->

                        Text(
                            text = (index + 1).toString() + ". " + step,
                            color = FaIce,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    if (current.never.isNotEmpty()) {

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "متعملش",
                            color = FaRed,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        current.never.forEach { item ->

                            Text(
                                text = "• " + item,
                                color = FaIce,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "المصدر: " + current.source,
                        color = FaSteel,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
