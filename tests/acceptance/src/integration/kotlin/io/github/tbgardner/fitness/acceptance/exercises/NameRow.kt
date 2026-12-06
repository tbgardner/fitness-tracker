package io.github.tbgardner.fitness.acceptance.exercises

/** The name column of an example row: the name, and how its whitespace is described (TST-001 cases). Shown by its description. */
class NameRow(val name: String, val whitespace: String) {
    override fun toString(): String = whitespace
}

/** U+00A0, written as an escape in the cases (" "). */
const val NBSP = " "
