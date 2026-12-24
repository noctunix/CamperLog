package app.restvolt.camperlog.domain

/**
 * Die Vorlage, die der Checklisten-Shortcut startet: die feste, sonst die zuletzt gestartete, sonst die
 * erste angepinnte; eine nicht mehr vorhandene Vorlage zählt jeweils als nicht gesetzt.
 *
 * @param templates alle vorhandenen Vorlagen in Anzeigereihenfolge
 * @param fixedTemplateId id der im Shortcut fest gewählten Vorlage, oder `null` für "zuletzt verwendet"
 * @param lastUsedTemplateId id der zuletzt gestarteten Vorlage, oder `null`
 * @return die Zielvorlage, oder `null`, wenn der Shortcut entfallen soll
 */
fun resolveShortcutTemplate(templates: List<ChecklistTemplate>, fixedTemplateId: Long?, lastUsedTemplateId: Long?): ChecklistTemplate? =
    templates.firstOrNull { it.id == fixedTemplateId }
        ?: templates.firstOrNull { it.id == lastUsedTemplateId }
        ?: templates.firstOrNull { it.pinned }

/**
 * Die begonnene, noch nicht erledigte Checkliste mit dem Namen [templateName].
 *
 * @param templateName Name der Vorlage, nach dem die Checkliste benannt ist
 * @return die erste passende Checkliste in der Reihenfolge der Liste, oder `null`
 */
fun List<Checklist>.findOpenChecklist(templateName: String): Checklist? = firstOrNull { it.title == templateName && !it.isComplete }
