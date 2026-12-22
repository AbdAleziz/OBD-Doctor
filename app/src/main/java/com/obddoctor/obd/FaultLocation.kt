package com.obddoctor.obd

/** موقع تقريبي على مخطط علوي عام: x من يسار السيارة (السائق) إلى يمينها، y من المقدمة (0) إلى المؤخرة (1). */
data class FaultSpot(val ar: String, val en: String, val points: List<Pair<Float, Float>>)

object FaultLocation {
    private fun spot(ar: String, en: String, vararg p: Pair<Float, Float>) = FaultSpot(ar, en, p.toList())

    private val exhaustFront = spot("حساس الأوكسجين الأمامي (على العادم قرب المحرك)", "Upstream oxygen sensor", .50f to .33f)
    private val exhaustRear = spot("حساس الأوكسجين الخلفي (بعد الكتلايزر، تحت السيارة)", "Downstream oxygen sensor", .50f to .50f)
    private val intake = spot("مجرى هواء المحرك", "Air intake", .28f to .17f)
    private val gearbox = spot("ناقل الحركة (الجير)", "Transmission", .50f to .37f)
    private val tank = spot("خزان الوقود ونظام التبخير", "Fuel tank / EVAP", .50f to .74f)

    private val ranges: List<Pair<IntRange, FaultSpot>> = listOf(
        // الأرقام هنا بالنظام السادس عشر كما تُكتب في الكود
        0x0016..0x0019 to spot("توقيت المحرك (حساسا الكرنك والكامات)", "Cam/crank timing", .50f to .20f),
        0x0030..0x0032 to exhaustFront, 0x0036..0x0038 to exhaustRear,
        0x0050..0x0052 to exhaustFront, 0x0056..0x0058 to exhaustRear,
        0x0087..0x0088 to spot("دائرة ضغط الوقود", "Fuel pressure system", .62f to .23f, .50f to .74f),
        0x0100..0x0104 to spot("حساس تدفق الهواء MAF (بعد فلتر الهواء)", "Mass air flow sensor", .28f to .17f),
        0x0105..0x0109 to spot("حساس ضغط المانيفولد MAP", "MAP sensor", .42f to .19f),
        0x0110..0x0114 to spot("حساس حرارة الهواء الداخل", "Intake air temperature sensor", .28f to .17f),
        0x0115..0x0119 to spot("حساس حرارة ماء التبريد", "Coolant temperature sensor", .62f to .20f),
        0x0120..0x0124 to spot("بوابة الهواء (الثروتل)", "Throttle position sensor", .40f to .18f),
        0x0125..0x0125 to spot("دورة التبريد", "Cooling system", .50f to .10f),
        0x0128..0x0128 to spot("الثرموستات", "Thermostat", .58f to .17f),
        0x0130..0x0135 to exhaustFront, 0x0136..0x0141 to exhaustRear,
        0x0150..0x0155 to exhaustFront, 0x0156..0x0161 to exhaustRear,
        0x0171..0x0175 to intake,
        0x0201..0x0208 to spot("رشاشات الوقود", "Fuel injectors", .50f to .21f),
        0x0230..0x0233 to spot("مضخة الوقود ودائرتها", "Fuel pump", .50f to .74f),
        0x0300..0x0312 to spot("البواجي والكويلات", "Spark plugs / coils", .50f to .22f),
        0x0325..0x0334 to spot("حساس الطرق (على بلوك المحرك)", "Knock sensor", .50f to .26f),
        0x0335..0x0339 to spot("حساس الكرنك (أسفل المحرك)", "Crankshaft position sensor", .50f to .28f),
        0x0340..0x0349 to spot("حساس الكامات (أعلى المحرك)", "Camshaft position sensor", .60f to .24f),
        0x0351..0x0358 to spot("كويلات الإشعال", "Ignition coils", .50f to .22f),
        0x0400..0x0408 to spot("صمام EGR", "EGR valve", .42f to .28f),
        0x0420..0x0434 to spot("الكتلايزر (دبة التلوث) تحت السيارة", "Catalytic converter", .50f to .44f),
        0x0440..0x0442 to tank,
        0x0443..0x0445 to spot("صمام تطهير التبخير Purge", "EVAP purge valve", .66f to .17f),
        0x0446..0x0457 to tank,
        0x0500..0x0503 to spot("حساس سرعة السيارة", "Vehicle speed sensor", .50f to .39f),
        0x0505..0x0507 to spot("بوابة الهواء وصمام السلانسيه", "Idle air control", .40f to .18f),
        0x0520..0x0524 to spot("حساس/دورة ضغط الزيت", "Oil pressure sensor", .40f to .26f),
        0x0560..0x0563 to spot("البطارية والدينمو", "Battery / alternator", .76f to .14f, .62f to .14f),
        0x0700..0x0799 to gearbox,
    )

    // العجلات حسب أسماء SAE في dtc/generic.tsv: الحساس وتغذيته وقرص الإشارة في نفس الموقع
    private val leftFront = spot("حساس سرعة العجلة الأمامية اليسرى ودائرته", "Left front wheel speed sensor circuit", .10f to .24f)
    private val rightFront = spot("حساس سرعة العجلة الأمامية اليمنى ودائرته", "Right front wheel speed sensor circuit", .90f to .24f)
    private val leftRear = spot("حساس سرعة العجلة الخلفية اليسرى ودائرته", "Left rear wheel speed sensor circuit", .10f to .78f)
    private val rightRear = spot("حساس سرعة العجلة الخلفية اليمنى ودائرته", "Right rear wheel speed sensor circuit", .90f to .78f)
    private val rearPair = spot("حساس سرعة العجلات الخلفية ودائرته", "Rear wheel speed sensor circuit", .10f to .78f, .90f to .78f)

    private val wheels = mapOf(
        "C0030" to leftFront, "C0031" to leftFront, "C0032" to leftFront,
        "C0033" to rightFront, "C0034" to rightFront, "C0035" to rightFront,
        "C0036" to leftRear, "C0037" to leftRear, "C0038" to leftRear,
        "C0039" to rightRear, "C003A" to rightRear, "C003B" to rightRear,
        "C003C" to rearPair, "C003D" to rearPair, "C003E" to rearPair,
    )

    /** null = لا نعرف الموقع؛ لا نخمّن. أكواد الشركات (P1xxx وغيرها) لا تُرسم. */
    fun locate(code: String): FaultSpot? {
        val c = code.trim().uppercase()
        wheels[c]?.let { return it }
        if (c.length != 5 || !c.startsWith("P0")) return null
        val n = c.substring(1).toIntOrNull(16) ?: return null
        return ranges.firstOrNull { n in it.first }?.second 
    }
}
