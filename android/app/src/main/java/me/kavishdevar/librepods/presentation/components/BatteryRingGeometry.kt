/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.components

/**
 * How iOS draws a battery ring, shared by the case popup and the app's battery header (measured
 * from iPadOS 27 recordings of both).
 *
 * While the buds are held at the Optimized Charge Limit the ring stops at a mark short of the top
 * and turns inward there into a short tick, with no track past it. Below the limit the level fills
 * as usual and the rest up to the mark, and the tick, are grey; once the limit is reached the fill
 * runs to the mark and down the tick.
 */
object BatteryRingGeometry {
    /** Where the mark sits for the 80 % limit, in degrees clockwise from the top (not at 80 %). */
    const val LIMIT_MARK_DEG = 313f

    /** The tick runs from the ring's middle in to this fraction of its radius. */
    const val TICK_INNER_RADIUS = 0.57f

    /** The track, iOS grey (#767680) at 12%: #E3E3E8 on the light page, #0E0E10 on black. */
    const val TRACK_ARGB = 0x1F767680

    /** The grey part up to the limit and its tick, the same grey at 24% (#1C1C1E on black). */
    const val LIMIT_ARGB = 0x3D767680

    /** Whether [percent] has reached [limit]; the fill then runs to the mark. */
    fun reached(percent: Int, limit: Int) = percent >= limit

    /**
     * The fill in degrees from the top: with the level (79% ends at 79% of the turn) until the
     * limit is reached, then to the mark.
     */
    fun fillSweep(percent: Int, limit: Int?): Float {
        val level = 360f * percent.coerceIn(0, 100) / 100f
        if (limit == null) return level
        return if (reached(percent, limit)) LIMIT_MARK_DEG else minOf(level, LIMIT_MARK_DEG)
    }
}
