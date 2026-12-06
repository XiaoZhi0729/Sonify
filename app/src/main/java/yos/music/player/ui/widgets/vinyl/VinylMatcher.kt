package yos.music.player.ui.widgets.vinyl

import me.tatarka.google.material.hct.Hct
import kotlin.math.cos

internal class VinylColor(val argb: Int, val population: Int) {
    val hct: Hct = Hct.fromInt(argb)
}

internal class VinylRecord(
    val file: String,
    val colors: List<VinylColor>,
    originalColors: List<Int> = colors.map { it.argb },
) {
    init {
        require(colors.size >= 2 && colors.all { it.population > 0 })
    }

    val primaryColor: VinylColor =
        colors.minWith(compareByDescending<VinylColor> { it.population }.thenBy { it.argb.toUInt() })

    // 保留原始油墨色用于单色/灰阶判断：微小彩色斑点可能在聚类中消失，
    // 同时要求实拍量化色本身保持中性，避免名义灰墨实际偏棕。
    val monochrome: Boolean = originalColors.isNotEmpty() && originalColors.all {
        val color = Hct.fromInt(it)
        color.chroma < 8.0 || color.tone < 5.0
    } && colors.all { it.hct.chroma < 8.0 }
}

internal data class VinylAdjustment(val red: Float, val green: Float, val blue: Float)

internal class VinylMatch(val record: VinylRecord, val adjustment: VinylAdjustment)

internal object VinylMatcher {
    fun match(
        coverColors: Map<Int, Int>,
        records: List<VinylRecord>,
        primaryColor: Int? = null,
    ): VinylMatch? {
        val cover = representatives(coverColors)
        if (cover.isEmpty()) return null
        val fullCover = coverColors.entries.filter { it.value > 0 }.map { VinylColor(it.key, it.value) }
        val extractedPrimary = primaryColor?.let(Hct::fromInt) ?: cover.first().hct
        val total = coverColors.values.filter { it > 0 }.sumOf { it.toDouble() }
        if (total <= 0.0) return null
        val neutralArea = coverColors.entries.filter {
            val color = Hct.fromInt(it.key)
            it.value > 0 && isNeutral(color)
        }.sumOf { it.value.toDouble() } / total
        // 高占比黑白/灰封面里的小块彩色高光不应取代中性主色。
        val primary = if (neutralArea >= 0.7) {
            cover.firstOrNull { isNeutral(it.hct) }?.hct ?: extractedPrimary
        } else {
            extractedPrimary
        }
        val primaryFocused = hasMutedGreenBrownPair(coverColors, primary)
        val achromaticArea = fullCover.filter { it.hct.chroma < 8.0 }.sumOf { it.population.toDouble() } / total
        val candidates = if (achromaticArea >= 0.85) {
            records.filter { it.monochrome }.ifEmpty { records }
        } else {
            records
        }
        var selected: VinylRecord? = null
        var bestDistance = Double.POSITIVE_INFINITY
        for (candidate in candidates) {
            val primaryFit = if (primaryFocused) {
                val area = candidate.colors.sumOf { it.population.toDouble() }
                candidate.colors.sumOf { it.population / area * primaryDistance(primary, it.hct) }
            } else {
                primaryDistance(primary, candidate.primaryColor.hct)
            }
            val distance = (if (primaryFocused) 0.25 else 1.0) * distributionDistance(cover, candidate.colors) +
                (if (primaryFocused) 6.0 else 2.0) * primaryFit +
                1.5 * unsupportedColorDistance(candidate.colors, fullCover)
            if (distance < bestDistance || (distance == bestDistance &&
                    (selected == null || candidate.file < selected.file))
            ) {
                selected = candidate
                bestDistance = distance
            }
        }
        val record = selected ?: return null
        return VinylMatch(
            record = record,
            adjustment = if (record.monochrome) VinylAdjustment(0f, 0f, 0f) else adjustment(record.colors, cover),
        )
    }

    private fun hasMutedGreenBrownPair(colors: Map<Int, Int>, primary: Hct): Boolean {
        if (primary.hue !in 115.0..235.0 || primary.chroma !in 8.0..32.0) return false
        var green = 0.0
        var brown = 0.0
        var total = 0.0
        for ((argb, population) in colors) {
            if (population <= 0) continue
            val color = Hct.fromInt(argb)
            total += population
            if (color.hue in 115.0..235.0 && color.chroma in 8.0..32.0 && color.tone in 25.0..95.0) {
                green += population
            }
            if (color.hue in 5.0..85.0 && color.chroma in 12.0..45.0 && color.tone in 15.0..80.0) {
                brown += population
            }
        }
        return total > 0.0 && green >= total * 0.1 && brown >= total * 0.1
    }

    private fun unsupportedColorDistance(record: List<VinylColor>, cover: List<VinylColor>): Double {
        val total = record.sumOf { it.population.toDouble() }
        return record.sumOf { color ->
            color.population / total * cover.minOf { hctDistanceSquared(color.hct, it.hct) }
        }
    }

    private fun primaryDistance(primary: Hct, body: Hct): Double {
        if (isNeutral(primary)) return hctDistanceSquared(primary, body)
        val chroma = primary.chroma - body.chroma
        val tone = primary.tone - body.tone
        val hue = if (isNeutral(body)) {
            1600.0
        } else {
            2.0 * maxOf(primary.chroma, 32.0) * maxOf(body.chroma, 32.0) *
                (1.0 - cos(Math.toRadians(primary.hue - body.hue)))
        }
        return 0.6 * chroma * chroma + hue + 0.75 * tone * tone
    }

    private fun isNeutral(color: Hct): Boolean =
        color.chroma < 8.0 || color.tone < 15.0 || color.tone > 95.0

    private fun representatives(colors: Map<Int, Int>): List<VinylColor> {
        val groups = mutableListOf<VinylColor>()
        for ((argb, population) in colors.entries
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key.toUInt() })) {
            val color = VinylColor(argb, population)
            val nearest = groups.indices.minByOrNull { hctDistanceSquared(color.hct, groups[it].hct) }
            if (nearest != null && hctDistanceSquared(color.hct, groups[nearest].hct) < 100.0) {
                val previous = groups[nearest]
                groups[nearest] = VinylColor(previous.argb, previous.population + population)
            } else {
                groups.add(color)
            }
        }
        return groups
            .sortedWith(compareByDescending<VinylColor> { it.population }.thenBy { it.argb.toUInt() })
            .take(4)
    }

    private class Edge(val to: Int, val reverse: Int, var capacity: Double, val cost: Double)

    private fun distributionDistance(from: List<VinylColor>, to: List<VinylColor>): Double {
        val sink = from.size + to.size + 1
        val graph = Array(sink + 1) { mutableListOf<Edge>() }
        fun connect(start: Int, end: Int, capacity: Double, cost: Double) {
            graph[start].add(Edge(end, graph[end].size, capacity, cost))
            graph[end].add(Edge(start, graph[start].lastIndex, 0.0, -cost))
        }
        val fromTotal = from.sumOf { it.population.toDouble() }
        val toTotal = to.sumOf { it.population.toDouble() }
        from.forEachIndexed { i, color ->
            connect(0, i + 1, color.population / fromTotal, 0.0)
            to.forEachIndexed { j, other ->
                connect(i + 1, from.size + j + 1, 1.0, hctDistanceSquared(color.hct, other.hct))
            }
        }
        to.forEachIndexed { j, color ->
            connect(from.size + j + 1, sink, color.population / toTotal, 0.0)
        }

        var remaining = 1.0
        var cost = 0.0
        while (remaining > 1e-9) {
            val distance = DoubleArray(graph.size) { Double.POSITIVE_INFINITY }
            val previousNode = IntArray(graph.size) { -1 }
            val previousEdge = IntArray(graph.size) { -1 }
            distance[0] = 0.0
            for (iteration in 0 until graph.lastIndex) {
                var changed = false
                graph.forEachIndexed { node, edges ->
                    if (distance[node].isFinite()) {
                        edges.forEachIndexed { index, edge ->
                            val next = distance[node] + edge.cost
                            if (edge.capacity > 1e-9 && next < distance[edge.to] - 1e-9) {
                                distance[edge.to] = next
                                previousNode[edge.to] = node
                                previousEdge[edge.to] = index
                                changed = true
                            }
                        }
                    }
                }
                if (!changed) break
            }
            check(previousNode[sink] >= 0)
            var amount = remaining
            var node = sink
            while (node != 0) {
                val edge = graph[previousNode[node]][previousEdge[node]]
                amount = minOf(amount, edge.capacity)
                node = previousNode[node]
            }
            node = sink
            while (node != 0) {
                val edge = graph[previousNode[node]][previousEdge[node]]
                edge.capacity -= amount
                graph[node][edge.reverse].capacity += amount
                cost += amount * edge.cost
                node = previousNode[node]
            }
            remaining -= amount
        }
        return cost.coerceAtLeast(0.0)
    }

    private fun adjustment(source: List<VinylColor>, target: List<VinylColor>): VinylAdjustment {
        val total = source.sumOf { it.population.toDouble() }
        var red = 0.0
        var green = 0.0
        var blue = 0.0
        for (color in source) {
            val nearest = target.minBy { hctDistanceSquared(color.hct, it.hct) }.hct
            val hct = color.hct
            val hueDelta = if (minOf(hct.chroma, nearest.chroma) < 8.0) {
                0.0
            } else {
                (((nearest.hue - hct.hue + 540.0) % 360.0 - 180.0) * 0.12).coerceIn(-6.0, 6.0)
            }
            val adjusted = Hct.from(
                hct.hue + hueDelta,
                (hct.chroma + ((nearest.chroma - hct.chroma) * 0.12).coerceIn(-4.0, 4.0)).coerceAtLeast(0.0),
                (hct.tone + ((nearest.tone - hct.tone) * 0.1).coerceIn(-3.0, 3.0)).coerceIn(0.0, 100.0),
            ).toInt()
            val weight = color.population / total
            red += (((adjusted ushr 16) and 255) - ((color.argb ushr 16) and 255)) * weight
            green += (((adjusted ushr 8) and 255) - ((color.argb ushr 8) and 255)) * weight
            blue += ((adjusted and 255) - (color.argb and 255)) * weight
        }
        return VinylAdjustment(
            red.coerceIn(-10.0, 10.0).toFloat(),
            green.coerceIn(-10.0, 10.0).toFloat(),
            blue.coerceIn(-10.0, 10.0).toFloat(),
        )
    }
}

internal fun hctDistanceSquared(a: Hct, b: Hct): Double {
    val angle = Math.toRadians(a.hue - b.hue)
    val chroma = a.chroma - b.chroma
    val tone = a.tone - b.tone
    return chroma * chroma + 2.0 * a.chroma * b.chroma * (1.0 - cos(angle)) + 0.75 * tone * tone
}
