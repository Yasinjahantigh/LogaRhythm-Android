package com.yasinjahantigh.logarhythm.ui.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Applies a lightweight tactile spring scale on press via [Modifier.Node], reading the animated
 * state strictly inside the placement graphicsLayer so parent layouts never recompose.
 */
fun Modifier.bounceOnPress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier = this then BounceOnPressElement(interactionSource, pressedScale)

private data class BounceOnPressElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float
) : ModifierNodeElement<BounceOnPressNode>() {
    override fun create() = BounceOnPressNode(interactionSource, pressedScale)
    override fun update(node: BounceOnPressNode) {
        node.update(interactionSource, pressedScale)
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "bounceOnPress"
        properties["pressedScale"] = pressedScale
    }
}

private class BounceOnPressNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float
) : Modifier.Node(), LayoutModifierNode {
    private val scale = Animatable(1f)
    private var collectJob: Job? = null

    override fun onAttach() {
        startCollecting()
    }

    fun update(newSource: InteractionSource, newPressedScale: Float) {
        pressedScale = newPressedScale
        if (interactionSource !== newSource) {
            interactionSource = newSource
            if (isAttached) startCollecting()
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            var pressCount = 0
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressCount++
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        if (pressCount > 0) pressCount--
                    }
                }
                val target = if (pressCount > 0) pressedScale else 1f
                launch {
                    scale.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f)
                    )
                }
            }
        }
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scale.value
                scaleX = s
                scaleY = s
            }
        }
    }
}

/**
 * Lightweight single-driver staggered entrance (fade + gentle upward glide) using [Modifier.Node]
 * so scrolling lists pay zero per-item composition overhead.
 */
fun Modifier.staggeredEntrance(
    index: Int = 0,
    delayStepMs: Int = 28,
    slideDistancePx: Float = 18f
): Modifier = this then StaggeredEntranceElement(index, delayStepMs, slideDistancePx)

private data class StaggeredEntranceElement(
    val index: Int,
    val delayStepMs: Int,
    val slideDistancePx: Float
) : ModifierNodeElement<StaggeredEntranceNode>() {
    override fun create() = StaggeredEntranceNode(index, delayStepMs, slideDistancePx)
    override fun update(node: StaggeredEntranceNode) {
        node.slideDistancePx = slideDistancePx
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "staggeredEntrance"
        properties["index"] = index
    }
}

private class StaggeredEntranceNode(
    private val index: Int,
    private val delayStepMs: Int,
    var slideDistancePx: Float
) : Modifier.Node(), LayoutModifierNode {
    private val progress = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            val wait = (index.coerceIn(0, 4) * delayStepMs).toLong()
            if (wait > 0L) delay(wait)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val t = progress.value
                alpha = t
                translationY = slideDistancePx * (1f - t)
                val s = 0.985f + 0.015f * t
                scaleX = s
                scaleY = s
            }
        }
    }
}
