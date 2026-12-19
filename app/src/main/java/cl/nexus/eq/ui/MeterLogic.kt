package cl.nexus.eq.ui

enum class MeterZone { SAFE, WARM, HOT }

/** Segmentos encendidos del medidor LED: de [floorDb] (0 segmentos) a 0 dBFS (todos). */
fun litSegments(dbfs: Double, segments: Int = 24, floorDb: Double = -60.0): Int {
    if (dbfs.isNaN()) return 0
    return Math.round((dbfs - floorDb) / -floorDb * segments).toInt().coerceIn(0, segments)
}

/** HOT desde el techo del limitador (−1 dBFS con holgura), WARM desde −6 dBFS. */
fun meterZone(dbfs: Double): MeterZone = when {
    dbfs >= -1.15 -> MeterZone.HOT
    dbfs >= -6.0 -> MeterZone.WARM
    else -> MeterZone.SAFE
}

/** Zona del segmento [index], según el nivel (dBFS) que representa su borde superior. */
fun segmentZone(index: Int, segments: Int = 24, floorDb: Double = -60.0): MeterZone =
    meterZone(floorDb + (index + 1).toDouble() / segments * -floorDb)
