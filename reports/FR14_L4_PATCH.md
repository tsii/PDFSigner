# FR-14 L4 Patch — per-field editor + Previous/Next wiring (apply after merging lane l2f)

Lane l2f removed `S05FieldEditors.kt` / the S05 preview + strings and shipped `ui/screens/FieldNavRow.kt`
(`FieldStep`, `fieldReadingOrder()`, `FieldNavRow`) with order tests. It converted
`AppInteractionModesTest` + `Acc3RepairWitnessTest` to per-field semantics. AppGraph.kt/PdfSignerApp.kt are yours:

1. **PdfSignerApp.kt:52** — delete `import ...FieldEditorsScreen` (file no longer exists). Keep `FieldEditor` only if you keep a per-field editor composable; else drop :48 too.
2. **PdfSignerApp.kt:878-894** — replace the `FieldEditorsScreen(...)` call with the per-field editor sheet: context fills the sheet with `graph.editingField!!` ONLY; title + text-field label = `field.qualifiedName.substringAfterLast('.'); Done = `graph.commitFieldEditor()`, Back/dismiss = `graph.exitToBrowse()`/commit, and render `FieldNavRow` from `fieldReadingOrder(graph.fields.map { FieldStep(primaryWidget...) })`.
3. **PdfSignerApp.kt:908-936** — delete `unifiedFieldEditors()` entirely; no all-fields generation survives (FR-14).
4. **PdfSignerApp.kt:137** — `AppMode.FieldEditor -> FieldEditorHost(...)` stays; rewire the host body per (2).
5. **AppGraph.kt:1269-1271** — openFieldEditor: keep `editingField = field; enterMode(FieldEditor)`; drop `fieldEditorDrafts.clear()` (drafts are per-field now) or keep as harmless reset.
6. **AppGraph.kt:1306-1313** — commitFieldEditor: commit ONLY `editingField.qualifiedName`'s draft (keep dropdown/radio pre-commit as-is), then clear drafts, null `editingField`, `exitToBrowse()`. Comment :1302 references the unified sheet → reword.
7. **AppGraph.kt:66/145-146** — comments say "S05"/"UNIFIED" → reword to per-field editor (FR-14).
App tests (already flipped by l2f) go green with (6): Done must NOT commit other fields' drafts.
