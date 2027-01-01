package com.example.expensetracker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.expensetracker.model.AppCurrency
import com.example.expensetracker.model.CategoryBreakdownItem
import com.example.expensetracker.model.ChartBarPoint
import com.example.expensetracker.model.formatCompactAmount
import com.example.expensetracker.model.formatCurrency
import com.example.expensetracker.ui.theme.ExpenseRed
import com.example.expensetracker.ui.theme.IncomeGreen
import com.example.expensetracker.ui.theme.InvestBlue
import com.example.expensetracker.ui.theme.WarningAmber

@Composable
fun BudgetProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    overrideBarColor: Color? = null
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 450),
        label = "budgetProgress"
    )
    val barColor = overrideBarColor ?: when {
        progress >= 1f -> ExpenseRed
        progress >= 0.8f -> WarningAmber
        else -> IncomeGreen
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(percent = 50))
            .background(trackColor)
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdownItem>,
    totalAmountMinor: Long,
    currency: AppCurrency,
    modifier: Modifier = Modifier,
    centerLabel: String = "Total spent",
    strokeWidth: Dp = 20.dp
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier.size(188.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            if (items.isEmpty() || totalAmountMinor <= 0L) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                )
            } else {
                val gapDegrees = if (items.size > 1) 2.5f else 0f
                var startAngle = -90f
                items.forEach { item ->
                    val rawSweep = item.share * 360f
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
                    drawArc(
                        color = item.category.color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatCurrency(totalAmountMinor, currency),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SpendingBarChart(
    points: List<ChartBarPoint>,
    selectedIndex: Int?,
    onSelectIndex: (Int) -> Unit,
    currency: AppCurrency,
    modifier: Modifier = Modifier
) {
    val maxExpense = (points.maxOfOrNull { it.expenseMinor } ?: 0L).coerceAtLeast(1L)
    val dark = isSystemInDarkTheme()
    val defaultBarColor = MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.45f else 0.28f)
    val highlightColor = MaterialTheme.colorScheme.primary
    val selectedColor = ExpenseRed
    val activePoint = selectedIndex?.let { points.getOrNull(it) }
        ?: points.firstOrNull { it.isHighlighted }
        ?: points.maxByOrNull { it.expenseMinor }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = activePoint?.fullLabel ?: "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(activePoint?.expenseMinor ?: 0L, currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Peak: ${formatCompactAmount(points.maxOfOrNull { it.expenseMinor } ?: 0L, currency)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
            horizontalArrangement = Arrangement.spacedBy(if (points.size > 8) 4.dp else 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEachIndexed { idx, point ->
                val isSelected = selectedIndex == idx
                val barFraction = if (point.expenseMinor <= 0L) {
                    0.03f
                } else {
                    (point.expenseMinor.toFloat() / maxExpense.toFloat()).coerceIn(0.06f, 1f)
                }
                val animatedFraction by animateFloatAsState(
                    targetValue = barFraction,
                    animationSpec = tween(durationMillis = 350),
                    label = "bar_$idx"
                )
                val barColor = when {
                    isSelected -> selectedColor
                    point.isHighlighted -> highlightColor
                    point.expenseMinor <= 0L -> MaterialTheme.colorScheme.surfaceVariant
                    else -> defaultBarColor
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectIndex(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (points.size > 8) 0.78f else 0.62f)
                            .weight(1f),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(animatedFraction)
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(barColor)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = point.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected || point.isHighlighted) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected || point.isHighlighted) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun IncomeExpenseComparisonBar(
    incomeMinor: Long,
    expenseMinor: Long,
    currency: AppCurrency,
    modifier: Modifier = Modifier,
    investmentMinor: Long = 0L
) {
    val total = (incomeMinor + expenseMinor + investmentMinor).coerceAtLeast(1L)
    val incomeShare = (incomeMinor.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val investShare = (investmentMinor.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val expenseShare = (expenseMinor.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val animatedIncome by animateFloatAsState(
        targetValue = incomeShare,
        animationSpec = tween(450),
        label = "incomeShare"
    )
    val animatedInvest by animateFloatAsState(
        targetValue = investShare,
        animationSpec = tween(450),
        label = "investShare"
    )
    val animatedExpense by animateFloatAsState(
        targetValue = expenseShare,
        animationSpec = tween(450),
        label = "expenseShare"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Income",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(incomeMinor, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = IncomeGreen
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Invested",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(investmentMinor, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = InvestBlue
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Expenses",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(expenseMinor, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ExpenseRed
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (animatedIncome > 0f) {
                Box(
                    modifier = Modifier
                        .weight(animatedIncome.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(IncomeGreen)
                )
            }
            if (animatedInvest > 0f) {
                Box(
                    modifier = Modifier
                        .weight(animatedInvest.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(InvestBlue)
                )
            }
            if (animatedExpense > 0f) {
                Box(
                    modifier = Modifier
                        .weight(animatedExpense.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(ExpenseRed)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        val net = incomeMinor - expenseMinor - investmentMinor
        Text(
            text = when {
                net >= 0 -> "Leftover cash: ${formatCurrency(net, currency, showPlusSign = true)}"
                else -> "Shortfall: ${formatCurrency(net, currency)}"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (net >= 0) IncomeGreen else ExpenseRed,
            fontWeight = FontWeight.Medium
        )
    }
}
