package com.justlift

/** Starter content so the app is usable before typing everything in on a phone. */
object Templates {
    fun pushPullLegs(): Pair<List<Exercise>, Split> {
        val ex = mutableMapOf<String, Exercise>()
        fun add(
            name: String,
            type: ProgressionType = ProgressionType.DOUBLE_RIR,
            min: Int = 8,
            max: Int = 12,
            inc: Double = 5.0,
            rest: Int = 120,
        ) {
            ex[name] = Exercise(name = name, progression = type, minReps = min, maxReps = max, linearReps = 5, increment = inc, restSeconds = rest)
        }

        // Push
        add("Barbell Bench Press", ProgressionType.LINEAR, inc = 5.0, rest = 180)
        add("Dumbbell Bench Press", min = 6, max = 10, rest = 150)
        add("Machine Chest Press", min = 8, max = 12)
        add("Overhead Press", ProgressionType.LINEAR, rest = 180)
        add("Seated Dumbbell Shoulder Press", min = 6, max = 10, rest = 150)
        add("Machine Shoulder Press")
        add("Incline Dumbbell Press", min = 8, max = 12)
        add("Incline Machine Press")
        add("Cable Lateral Raise", min = 12, max = 20, inc = 2.5, rest = 60)
        add("Dumbbell Lateral Raise", min = 12, max = 20, rest = 60)
        add("Triceps Pushdown", min = 10, max = 15, rest = 75)
        add("Overhead Cable Triceps Extension", min = 10, max = 15, rest = 75)
        // Pull
        add("Barbell Row", ProgressionType.LINEAR, rest = 150)
        add("Chest-Supported Row", min = 8, max = 12)
        add("Seated Cable Row", min = 8, max = 12)
        add("Lat Pulldown", min = 8, max = 12)
        add("Pull-Up (assisted / weighted)", min = 6, max = 10, rest = 150)
        add("Face Pull", min = 12, max = 20, rest = 60)
        add("Rear Delt Fly (machine)", min = 12, max = 20, rest = 60)
        add("Dumbbell Curl", min = 8, max = 12, rest = 75)
        add("Cable Curl", min = 10, max = 15, rest = 75)
        // Legs
        add("Back Squat", ProgressionType.LINEAR, inc = 5.0, rest = 180)
        add("Hack Squat", min = 6, max = 10, rest = 150)
        add("Leg Press", min = 8, max = 12, inc = 10.0, rest = 150)
        add("Romanian Deadlift", min = 6, max = 10, rest = 150)
        add("Dumbbell Romanian Deadlift", min = 8, max = 12, rest = 120)
        add("Leg Curl", min = 10, max = 15, rest = 75)
        add("Leg Extension", min = 10, max = 15, rest = 75)
        add("Standing Calf Raise", min = 10, max = 15, rest = 60)
        add("Seated Calf Raise", min = 12, max = 20, rest = 60)

        fun alts(name: String, vararg others: String) {
            ex[name] = ex.getValue(name).copy(alternateIds = others.map { ex.getValue(it).id })
        }
        alts("Barbell Bench Press", "Dumbbell Bench Press", "Machine Chest Press")
        alts("Overhead Press", "Seated Dumbbell Shoulder Press", "Machine Shoulder Press")
        alts("Incline Dumbbell Press", "Incline Machine Press")
        alts("Cable Lateral Raise", "Dumbbell Lateral Raise")
        alts("Triceps Pushdown", "Overhead Cable Triceps Extension")
        alts("Barbell Row", "Chest-Supported Row", "Seated Cable Row")
        alts("Lat Pulldown", "Pull-Up (assisted / weighted)")
        alts("Face Pull", "Rear Delt Fly (machine)")
        alts("Dumbbell Curl", "Cable Curl")
        alts("Back Squat", "Hack Squat", "Leg Press")
        alts("Romanian Deadlift", "Dumbbell Romanian Deadlift")
        alts("Leg Curl", "Leg Extension")
        alts("Standing Calf Raise", "Seated Calf Raise")

        fun slot(name: String, sets: Int = 3, core: Boolean = false) = Slot(exerciseId = ex.getValue(name).id, sets = sets, core = core)
        val split = Split(
            name = "Push / Pull / Legs",
            deloadEveryWeeks = 5,
            days = listOf(
                SplitDay(
                    name = "Push",
                    slots = listOf(
                        slot("Barbell Bench Press", core = true), slot("Overhead Press"), slot("Incline Dumbbell Press"),
                        slot("Cable Lateral Raise"), slot("Triceps Pushdown"),
                    ),
                ),
                SplitDay(
                    name = "Pull",
                    slots = listOf(
                        slot("Barbell Row", core = true), slot("Lat Pulldown"), slot("Face Pull"), slot("Dumbbell Curl"),
                    ),
                ),
                SplitDay(
                    name = "Legs",
                    slots = listOf(
                        slot("Back Squat", core = true), slot("Romanian Deadlift"), slot("Leg Curl"), slot("Standing Calf Raise"),
                    ),
                ),
            ),
        )
        return ex.values.map { MuscleGuess.fillMissing(it).copy(equipmentVaries = EquipmentGuess.varies(it.name)) } to split
    }
}
