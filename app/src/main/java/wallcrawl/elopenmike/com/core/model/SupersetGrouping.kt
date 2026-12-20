package wallcrawl.elopenmike.com.core.model

/**
 * Pure superset / alternating-pair grouping rules shared by templates, active workouts,
 * and serialization codecs.
 *
 * Contiguous exercises sharing the same non-null [groupId] form a superset block when at
 * least two exercises belong to the run. Singletons carry no superset badge and behave as
 * standalone exercises.
 */
object SupersetGrouping {
    const val MAX_GROUP_ID_LENGTH = 64

    fun requireValidGroupId(groupId: String?) {
        if (groupId == null) return
        require(groupId.isNotBlank() && groupId.length <= MAX_GROUP_ID_LENGTH) {
            "Superset group id must contain 1 to $MAX_GROUP_ID_LENGTH non-blank characters."
        }
        require(groupId.none(Char::isISOControl)) {
            "Superset group id must not contain control characters."
        }
    }

    /** Every contiguous run of two or more exercises sharing the same non-null group id. */
    fun blocksFor(groupIds: List<String?>): List<SupersetBlock> {
        val blocks = mutableListOf<SupersetBlock>()
        var start = 0
        while (start < groupIds.size) {
            val id = groupIds[start]
            if (id == null) {
                start += 1
                continue
            }
            var end = start + 1
            while (end < groupIds.size && groupIds[end] == id) {
                end += 1
            }
            if (end - start >= 2) {
                val letter = letterFor(blocks.size)
                blocks += SupersetBlock(
                    groupId = id,
                    groupLetter = letter,
                    indices = (start until end).toList()
                )
            }
            start = end
        }
        return blocks
    }

    /** Position-aligned labels (`A1`, `A2`, `B1`, ...) for each exercise; null for standalone exercises. */
    fun labelsFor(groupIds: List<String?>): List<SupersetLabel?> {
        val labels = MutableList<SupersetLabel?>(groupIds.size) { null }
        blocksFor(groupIds).forEach { block ->
            block.indices.forEachIndexed { offset, index ->
                labels[index] = SupersetLabel(
                    groupId = block.groupId,
                    groupLetter = block.groupLetter,
                    positionInGroup = offset + 1,
                    groupSize = block.indices.size
                )
            }
        }
        return labels
    }

    /** The contiguous superset block containing [index], or null if standalone. */
    fun blockContaining(groupIds: List<String?>, index: Int): SupersetBlock? =
        blocksFor(groupIds).firstOrNull { index in it.indices }

    /**
     * Clears any non-null group id that no longer belongs to a contiguous run of at least
     * two exercises (for example after removing or moving one exercise out of a pair).
     */
    fun cleanupSingletonGroupIds(groupIds: List<String?>): List<String?> {
        val groupedIndices = blocksFor(groupIds).flatMapTo(mutableSetOf()) { it.indices }
        return groupIds.mapIndexed { index, groupId ->
            if (index in groupedIndices) groupId else null
        }
    }

    /**
     * Computes the active-workout transition after a set on [completedExerciseIndex] transitions
     * from incomplete to complete.
     *
     * Returns null when [completedExerciseIndex] is not in a superset block (ordinary standalone
     * exercise behavior applies). Within a superset block:
     * - If a later member in the block still has an unresolved set, advance directly to that
     *   member without starting the inter-round rest timer (`A1 -> B1`).
     * - Otherwise the round is complete: start rest using the completed exercise's rest target
     *   and return to the first member in the block that still has an unresolved set
     *   (`B1 -> rest -> A2`), or stay put if every set in the block is resolved.
     */
    fun nextStepAfterCompletion(
        exercises: List<WorkoutExercise>,
        completedExerciseIndex: Int,
        justResolvedSetId: String? = null
    ): SupersetStepOutcome? {
        if (completedExerciseIndex !in exercises.indices) return null
        val block = blockContaining(exercises.map { it.supersetGroupId }, completedExerciseIndex)
            ?: return null
        val positionInBlock = block.indices.indexOf(completedExerciseIndex)
        if (positionInBlock < 0) return null

        fun hasOpenSet(exerciseIndex: Int): Boolean =
            exercises[exerciseIndex].sets.any { set -> !set.isResolved && set.id != justResolvedSetId }

        for (offset in (positionInBlock + 1) until block.indices.size) {
            val candidate = block.indices[offset]
            if (hasOpenSet(candidate)) {
                return SupersetStepOutcome(
                    nextExerciseIndex = candidate,
                    shouldStartRest = false
                )
            }
        }

        for (offset in 0..positionInBlock) {
            val candidate = block.indices[offset]
            if (hasOpenSet(candidate)) {
                return SupersetStepOutcome(
                    nextExerciseIndex = candidate,
                    shouldStartRest = true
                )
            }
        }

        return SupersetStepOutcome(
            nextExerciseIndex = completedExerciseIndex,
            shouldStartRest = true
        )
    }

    internal fun letterFor(blockIndex: Int): String {
        require(blockIndex >= 0)
        var value = blockIndex
        val result = StringBuilder()
        do {
            result.append(('A'.code + (value % 26)).toChar())
            value = (value / 26) - 1
        } while (value >= 0)
        return result.reverse().toString()
    }
}

data class SupersetBlock(
    val groupId: String,
    val groupLetter: String,
    val indices: List<Int>
)

data class SupersetLabel(
    val groupId: String,
    val groupLetter: String,
    val positionInGroup: Int,
    val groupSize: Int
) {
    val shortTag: String get() = "$groupLetter$positionInGroup"
}

data class SupersetStepOutcome(
    val nextExerciseIndex: Int,
    val shouldStartRest: Boolean
)
