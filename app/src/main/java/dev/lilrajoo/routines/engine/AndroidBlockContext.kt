package dev.lilrajoo.routines.engine

import android.content.Context
import dev.lilrajoo.routines.data.Settings
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

class AndroidBlockContext(
    override val android: Context,
    private val settings: Settings,
    override val now: ZonedDateTime = ZonedDateTime.now(),
) : BlockContext {
    override suspend fun isInsidePlace(placeId: Long): Boolean =
        settings.insidePlaceAreas.first()[placeId].orEmpty().isNotEmpty()
}
