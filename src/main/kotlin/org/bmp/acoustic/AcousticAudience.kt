package org.bmp.acoustic

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3

/** Snapshot selectors for play, update and stop. Reuse a snapshot to address the original listeners. */
object AcousticAudience {
    @JvmStatic
    fun nearby(level: ServerLevel, center: Vec3, radius: Double): List<ServerPlayer> {
        require(radius.isFinite() && radius >= 0.0) { "Radius must be finite and non-negative" }
        val squared = radius * radius
        return level.players().filter { it.distanceToSqr(center) <= squared }
    }

    @JvmStatic
    @JvmOverloads
    fun teamOf(player: ServerPlayer, includeSelf: Boolean = true): List<ServerPlayer> {
        val team = player.team ?: return if (includeSelf) listOf(player) else emptyList()
        return player.serverLevel().server.playerList.players.filter {
            it.team == team && (includeSelf || it.uuid != player.uuid)
        }
    }
}
