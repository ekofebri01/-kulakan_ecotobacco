package com.aistudio.ecotobacco.kfzqw.widget

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.ecotobacco.kfzqw.data.local.TobaccoDatabase
import com.aistudio.ecotobacco.kfzqw.ui.theme.EcoTobaccoTheme

enum class QuickWidgetViewMode(val key: String) {
    KULAKAN("kulakan"),
    PLANS("plans"),
    STOCK("stock");

    companion object {
        fun fromKey(raw: String?): QuickWidgetViewMode {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: KULAKAN
        }
    }
}

class QuickWidgetViewActivity : ComponentActivity() {

    private var activeModeState = mutableStateOf(QuickWidgetViewMode.KULAKAN)
    private var selectedPlanIdState = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        activeModeState.value = QuickWidgetViewMode.fromKey(intent?.getStringExtra(EXTRA_WIDGET_VIEW_MODE))
        selectedPlanIdState.value = null

        setContent {
            EcoTobaccoTheme(themeMode = "DARK") {
                val activeMode by activeModeState
                val selectedPlanId by selectedPlanIdState

                val dao = remember { TobaccoDatabase.getDatabase(applicationContext).tobaccoDao() }
                val transactions by dao.getAllTransactions().collectAsStateWithLifecycle(initialValue = emptyList())
                val plans by dao.getAllProcurementPlans().collectAsStateWithLifecycle(initialValue = emptyList())
                val products by dao.getAllProducts().collectAsStateWithLifecycle(initialValue = emptyList())

                val initialPeriod = remember {
                    WidgetDisplayConfigStore.load(applicationContext).kulakanPeriod
                }
                var activeKulakanPeriod by remember { mutableStateOf(initialPeriod) }

                val selectedPlan = remember(selectedPlanId, plans) {
                    plans.firstOrNull { it.plan.id == selectedPlanId }
                }

                val isInPlanDetail = activeMode == QuickWidgetViewMode.PLANS && selectedPlan != null

                BackHandler {
                    if (isInPlanDetail) {
                        selectedPlanIdState.value = null
                    } else {
                        finish()
                    }
                }

                val accentColor = when (activeMode) {
                    QuickWidgetViewMode.KULAKAN -> Color(0xFF10B981)
                    QuickWidgetViewMode.PLANS -> Color(0xFF38BDF8)
                    QuickWidgetViewMode.STOCK -> Color(0xFFF59E0B)
                }

                val headerTitle = when (activeMode) {
                    QuickWidgetViewMode.KULAKAN -> "Rekap Kulakan"
                    QuickWidgetViewMode.PLANS -> {
                        if (selectedPlan != null) {
                            selectedPlan.plan.supplierName.ifBlank {
                                selectedPlan.plan.title.ifBlank { "Detail Rencana" }
                            }
                        } else {
                            "Rencana Kulakan"
                        }
                    }
                    QuickWidgetViewMode.STOCK -> "Katalog Stok"
                }

                val headerSubtitle = when (activeMode) {
                    QuickWidgetViewMode.KULAKAN -> "Akses cepat dari widget • ${activeKulakanPeriod.label}"
                    QuickWidgetViewMode.PLANS -> {
                        if (selectedPlan != null) {
                            "Checklist • ${formatPopupDate(selectedPlan.plan.date)}"
                        } else {
                            "Ketuk rencana untuk centang daftar belanja"
                        }
                    }
                    QuickWidgetViewMode.STOCK -> "${products.size} produk tersimpan di katalog"
                }

                val headerIcon = when (activeMode) {
                    QuickWidgetViewMode.KULAKAN -> Icons.Default.ShoppingBag
                    QuickWidgetViewMode.PLANS -> Icons.Default.ListAlt
                    QuickWidgetViewMode.STOCK -> Icons.Default.Inventory2
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() }
                        .testTag("quick_widget_backdrop"),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                            .fillMaxWidth(0.92f)
                            .padding(vertical = 12.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* Prevent dismiss when tapping card body */ }
                            .testTag("quick_widget_popup_card"),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        border = BorderStroke(1.5.dp, accentColor)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Pinned Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (isInPlanDetail) 8.dp else 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isInPlanDetail) {
                                    IconButton(
                                        onClick = { selectedPlanIdState.value = null },
                                        modifier = Modifier.testTag("quick_widget_back_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Kembali ke daftar rencana",
                                            tint = Color(0xFFCBD5E1)
                                        )
                                    }
                                } else {
                                    Surface(
                                        color = accentColor.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = headerIcon,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier
                                                .padding(7.dp)
                                                .size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = headerTitle,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 17.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = headerSubtitle,
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = { finish() },
                                    modifier = Modifier.testTag("quick_widget_close_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Tutup popup",
                                        tint = Color(0xFF94A3B8)
                                    )
                                }
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), thickness = 1.dp)

                            // Scrollable Dynamic Body
                            AnimatedContent(
                                targetState = activeMode,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "quick_widget_mode_content",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                            ) { mode ->
                                when (mode) {
                                    QuickWidgetViewMode.KULAKAN -> {
                                        QuickWidgetKulakanContent(
                                            transactions = transactions,
                                            activePeriod = activeKulakanPeriod,
                                            onPeriodChange = { activeKulakanPeriod = it },
                                            dao = dao
                                        )
                                    }
                                    QuickWidgetViewMode.PLANS -> {
                                        QuickWidgetPlansContent(
                                            plans = plans,
                                            selectedPlanId = selectedPlanId,
                                            onSelectPlan = { selectedPlanIdState.value = it },
                                            dao = dao
                                        )
                                    }
                                    QuickWidgetViewMode.STOCK -> {
                                        QuickWidgetStockContent(
                                            products = products
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), thickness = 1.dp)

                            // Pinned Footer
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { finish() },
                                    border = BorderStroke(1.dp, Color(0xFF334155)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_widget_footer_close")
                                ) {
                                    Text("Tutup", color = Color(0xFFCBD5E1), fontWeight = FontWeight.SemiBold)
                                }

                                when (activeMode) {
                                    QuickWidgetViewMode.KULAKAN -> {
                                        Button(
                                            onClick = {
                                                val intent = Intent(
                                                    this@QuickWidgetViewActivity,
                                                    QuickKulakanActivity::class.java
                                                ).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                                }
                                                startActivity(intent)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                            modifier = Modifier
                                                .weight(1.4f)
                                                .heightIn(min = 48.dp)
                                                .testTag("quick_widget_footer_add_kulakan")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Input Cepat", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    QuickWidgetViewMode.PLANS -> {
                                        if (!isInPlanDetail) {
                                            Button(
                                                onClick = {
                                                    val intent = Intent(
                                                        this@QuickWidgetViewActivity,
                                                        QuickPlanActivity::class.java
                                                    ).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                                    }
                                                    startActivity(intent)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                                modifier = Modifier
                                                    .weight(1.4f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_widget_footer_add_plan")
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.PlaylistAdd,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = Color(0xFF0F172A)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    "Buat Rencana",
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0F172A)
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = { selectedPlanIdState.value = null },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                                modifier = Modifier
                                                    .weight(1.4f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_widget_footer_plan_list")
                                            ) {
                                                Text(
                                                    "Daftar Rencana",
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0F172A)
                                                )
                                            }
                                        }
                                    }
                                    QuickWidgetViewMode.STOCK -> {
                                        // Only Close button needed for quick stock lookup
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newMode = QuickWidgetViewMode.fromKey(intent.getStringExtra(EXTRA_WIDGET_VIEW_MODE))
        activeModeState.value = newMode
        selectedPlanIdState.value = null
    }

    companion object {
        const val EXTRA_WIDGET_VIEW_MODE = "extra_widget_view_mode"
    }
}
