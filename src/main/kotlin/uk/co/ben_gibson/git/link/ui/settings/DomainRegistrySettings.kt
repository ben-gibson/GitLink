package uk.co.ben_gibson.git.link.ui.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.CollectionComboBoxModel
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.dsl.builder.Align
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.RightGap
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ColumnInfo
import com.intellij.util.ui.ListTableModel
import uk.co.ben_gibson.git.link.GitLinkBundle
import uk.co.ben_gibson.git.link.GitLinkBundle.message
import uk.co.ben_gibson.git.link.platform.PlatformRepository
import uk.co.ben_gibson.git.link.platform.RegisteredDomain
import uk.co.ben_gibson.git.link.ui.components.PlatformCellRenderer
import uk.co.ben_gibson.git.link.ui.validation.available
import uk.co.ben_gibson.git.link.ui.validation.domain
import uk.co.ben_gibson.git.link.ui.validation.notBlank
import javax.swing.ListSelectionModel

class DomainRegistrySettings : BoundConfigurable(message("settings.domain-registry.group.title")) {
    private val platforms = service<PlatformRepository>()
    private var registeredDomains = platforms.getRegisteredDomains()
    private val tableModel = createTableModel()

    private val table = TableView(tableModel).apply {
        setShowColumns(true)
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        emptyText.text = message("settings.domain-registry.table.empty")
    }

    private val tableContainer = ToolbarDecorator.createDecorator(table)
        .setAddAction { addDomain() }
        .setEditAction { editDomain() }
        .setRemoveAction { removeDomain() }
        .createPanel()

    override fun createPanel() = panel {
        ApplicationManager.getApplication()
            .messageBus
            .connect(disposable!!)
            .subscribe(PlatformRepository.ChangeListener.TOPIC, PlatformRepository.ChangeListener { refreshPlatforms() })

        row {
            text(message("settings.domain-registry.description"))
        }
        row {
            cell(tableContainer)
                .align(Align.FILL)
        }.resizableRow()
        row {
            browserLink(message("actions.report-bug.title"), GitLinkBundle.URL_BUG_REPORT)
        }
    }

    private fun createTableModel(): ListTableModel<RegisteredDomain> = ListTableModel(
        createColumn(message("settings.domain-registry.table.column.domain")) { it.domain },
        createColumn(message("settings.domain-registry.table.column.platform")) { it.platform.name },
    )

    private fun createColumn(name: String, formatter: (RegisteredDomain) -> String) =
        object : ColumnInfo<RegisteredDomain, String>(name) {
            override fun valueOf(item: RegisteredDomain) = formatter(item)
        }

    private fun addDomain() {
        val dialog = RegisterDomainDialog(registeredDomains)

        if (dialog.showAndGet()) {
            registeredDomains = registeredDomains.plus(dialog.registeredDomain)
            refreshTable()
        }
    }

    private fun editDomain() {
        val existing = table.selectedObject ?: return
        val dialog = RegisterDomainDialog(registeredDomains, existing)

        if (dialog.showAndGet()) {
            registeredDomains = registeredDomains.minus(existing).plus(dialog.registeredDomain)
            refreshTable()
        }
    }

    private fun removeDomain() {
        val existing = table.selectedObject ?: return

        registeredDomains = registeredDomains.minus(existing)
        refreshTable()
    }

    private fun refreshTable() {
        tableModel.items = registeredDomains.sortedBy { it.domain }
    }

    // A custom platform may have been renamed or removed while it still had domains registered against it.
    private fun refreshPlatforms() {
        registeredDomains = registeredDomains
            .mapNotNull { registered -> platforms.getById(registered.platform.id)?.let { registered.copy(platform = it) } }
            .toSet()
        refreshTable()
    }

    override fun reset() {
        super.reset()

        registeredDomains = platforms.getRegisteredDomains()
        refreshTable()
    }

    override fun isModified() : Boolean {
        return super.isModified() || registeredDomains != platforms.getRegisteredDomains()
    }

    override fun apply() {
        super.apply()

        platforms.saveRegisteredDomains(registeredDomains)
    }
}

private class RegisterDomainDialog(
    registeredDomains: Set<RegisteredDomain>,
    existing: RegisteredDomain? = null
) : DialogWrapper(false) {
    private val platforms = service<PlatformRepository>().getAll()
    private var domain = existing?.domain ?: ""
    // Left empty for a new domain, so that a platform has to be chosen rather than defaulting to the wrong one.
    private var platform = existing?.platform

    // The domain being edited is left out, otherwise changing only its platform would be rejected as a duplicate.
    private val unavailableDomains = registeredDomains.minus(setOfNotNull(existing)) +
        platforms.flatMap { platform -> platform.domains.map { RegisteredDomain(it.toString(), platform) } }

    val registeredDomain get() = RegisteredDomain(domain, requireNotNull(platform) { "A platform must be selected" })

    init {
        title = existing
            ?.let { message("settings.domain-registry.dialog.title.edit") }
            ?: message("settings.domain-registry.dialog.title.register")
        setOKButtonText(existing?.let { message("actions.update") } ?: message("actions.register"))
        setSize(600, 150)
        init()
    }

    override fun createCenterPanel() = panel {
        row(message("settings.domain-registry.dialog.field.domain.label")) {
            textField()
                .bindText(::domain)
                .validationOnApply { notBlank(it.text) ?: domain(it.text) ?: available(it.text, unavailableDomains) }
                .align(AlignX.FILL)
                .resizableColumn()
                .applyToComponent { emptyText.text = message("settings.domain-registry.dialog.field.domain.placeholder") }
                .gap(RightGap.SMALL)
            contextHelp(message("settings.domain-registry.dialog.field.domain.help"))
        }
        row(message("settings.domain-registry.dialog.field.platform.label")) {
            comboBox(CollectionComboBoxModel(platforms.sortedBy { it.name }, platform), PlatformCellRenderer())
                .bindItem(::platform)
                .validationOnApply { if (it.selectedItem == null) error(message("validation.required")) else null }
                .gap(RightGap.SMALL)
            contextHelp(message("settings.domain-registry.dialog.field.platform.help"))
        }
    }
}
