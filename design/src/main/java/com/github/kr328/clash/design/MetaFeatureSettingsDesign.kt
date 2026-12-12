package com.github.kr328.clash.design

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import androidx.core.widget.doOnTextChanged
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.ConfigurationOverride
import com.github.kr328.clash.design.databinding.DesignSettingsOverideBinding
import com.github.kr328.clash.design.databinding.DialogAgeKeyHelperBinding
import com.github.kr328.clash.design.dialog.confirm
import com.github.kr328.clash.design.preference.*
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MetaFeatureSettingsDesign(
    context: Context,
    configuration: ConfigurationOverride
) : Design<MetaFeatureSettingsDesign.Request>(context) {
    enum class Request {
        ResetOverride, ImportGeoIp, ImportGeoSite, ImportCountry, ImportASN
    }

    private val binding = DesignSettingsOverideBinding
        .inflate(context.layoutInflater, context.root, false)

    override val root: View
        get() = binding.root

    suspend fun requestResetConfirm(): Boolean = context.confirm(
        R.string.reset_override_settings,
        R.string.reset_override_settings_message,
    )

    init {
        binding.surface = surface
        binding.clearView.setOnClickListener { requests.trySend(Request.ResetOverride) }

        binding.activityBarLayout.applyFrom(context)

        binding.scrollRoot.bindAppBarElevation(binding.activityBarLayout)

        val screen = preferenceScreen(context) {
            category(R.string.age_key_category)

            fun ageKey(@StringRes title: Int, hybrid: Boolean) {
                clickable(title, summary = R.string.age_key_generate_summary) {
                    clicked { requestAgeKeyHelper(hybrid) }
                }
            }

            ageKey(R.string.age_key_type_x25519, hybrid = false)
            ageKey(R.string.age_key_type_hybrid, hybrid = true)

            category(R.string.settings)

            booleanOverride(configuration::unifiedDelay, R.string.unified_delay)

            booleanOverride(configuration::geodataMode, R.string.geodata_mode)

            booleanOverride(configuration::tcpConcurrent, R.string.tcp_concurrent)

            selectableList(
                value = configuration::findProcessMode,
                values = arrayOf(
                    null,
                    ConfigurationOverride.FindProcessMode.Off,
                    ConfigurationOverride.FindProcessMode.Strict,
                    ConfigurationOverride.FindProcessMode.Always
                ),
                valuesText = arrayOf(
                    R.string.dont_modify,
                    R.string.off,
                    R.string.strict,
                    R.string.always,
                ),
                title = R.string.find_process_mode,
            )

            category(R.string.sniffer_setting)

            val snifferDependencies: MutableList<Preference> = mutableListOf()

            val sniffer = booleanOverride(configuration.sniffer::enable, R.string.strategy) {
                listener = OnChangedListener {
                    val enabled = configuration.sniffer.enable != false
                    snifferDependencies.forEach { it.enabled = enabled }
                }
            }

            fun protocol(
                config: ConfigurationOverride.ProtocolConig,
                @StringRes ports: Int,
                @StringRes overrideDestination: Int,
            ) {
                editableTextList(config::ports, ports, snifferDependencies::add)
                booleanOverride(config::overrideDestination, overrideDestination, snifferDependencies::add)
            }

            val sniff = configuration.sniffer.sniff
            protocol(sniff.http, R.string.sniff_http_ports, R.string.sniff_http_override_destination)
            protocol(sniff.tls, R.string.sniff_tls_ports, R.string.sniff_tls_override_destination)
            protocol(sniff.quic, R.string.sniff_quic_ports, R.string.sniff_quic_override_destination)

            booleanOverride(
                configuration.sniffer::forceDnsMapping,
                R.string.force_dns_mapping,
                snifferDependencies::add,
            )

            booleanOverride(
                configuration.sniffer::parsePureIp,
                R.string.parse_pure_ip,
                snifferDependencies::add,
            )

            booleanOverride(
                configuration.sniffer::overrideDestination,
                R.string.override_destination,
                snifferDependencies::add,
            )

            editableTextList(
                value = configuration.sniffer::forceDomain,
                title = R.string.force_domain,
                configure = snifferDependencies::add,
            )

            editableTextList(
                value = configuration.sniffer::skipDomain,
                title = R.string.skip_domain,
                configure = snifferDependencies::add,
            )

            editableTextList(
                value = configuration.sniffer::skipSrcAddress,
                title = R.string.skip_src_address,
                configure = snifferDependencies::add,
            )

            editableTextList(
                value = configuration.sniffer::skipDstAddress,
                title = R.string.skip_dst_address,
                configure = snifferDependencies::add,
            )

            sniffer.listener?.onChanged()

            category(R.string.geox_files)

            fun importFile(@StringRes title: Int, request: Request) {
                clickable(title, summary = R.string.press_to_import) {
                    clicked { requests.trySend(request) }
                }
            }

            importFile(R.string.import_geoip_file, Request.ImportGeoIp)
            importFile(R.string.import_geosite_file, Request.ImportGeoSite)
            importFile(R.string.import_country_file, Request.ImportCountry)
            importFile(R.string.import_asn_file, Request.ImportASN)
        }

        binding.content.addView(screen.root)
    }

    private fun requestAgeKeyHelper(hybrid: Boolean) {
        launch(Dispatchers.Main) {
            val binding = DialogAgeKeyHelperBinding
                .inflate(context.layoutInflater, context.root, false)
            val dialog = MaterialAlertDialogBuilder(context)
                .setTitle(if (hybrid) R.string.age_key_type_hybrid else R.string.age_key_type_x25519)
                .setView(binding.root)
                .create()

            fun copy(label: String, value: String) {
                if (value.isBlank())
                    return

                val data = ClipData.newPlainText(label, value)
                context.getSystemService<ClipboardManager>()?.setPrimaryClip(data)

                launch { showToast(R.string.copied, ToastDuration.Short) }
            }

            fun patchSecretKeyState() {
                val secretKey = binding.secretKeyView.text?.toString() ?: ""
                val valid = secretKey.isBlank() || Clash.veritySecretKeys(secretKey)

                binding.secretKeyLayout.error = if (valid) null else context.getText(R.string.age_secret_key_error)
            }

            fun patchPublicKeyState() {
                val publicKey = binding.publicKeyView.text?.toString() ?: ""
                val valid = publicKey.isBlank() || Clash.verityPublicKeys(publicKey)

                binding.publicKeyLayout.error = if (valid) null else context.getText(R.string.age_public_key_error)
            }

            dialog.setOnShowListener {
                binding.secretKeyView.doOnTextChanged { _, _, _, _ -> patchSecretKeyState() }
                binding.publicKeyView.doOnTextChanged { _, _, _, _ -> patchPublicKeyState() }

                binding.generateView.setOnClickListener {
                    val keyPair = if (hybrid) {
                        Clash.genHybridKeyPair()
                    } else {
                        Clash.genX25519KeyPair()
                    }

                    binding.secretKeyView.setText(keyPair.secretKey)
                    binding.publicKeyView.setText(keyPair.publicKey)
                }

                binding.toPublicKeyView.setOnClickListener {
                    val publicKey = Clash.toPublicKeys(binding.secretKeyView.text?.toString() ?: "")
                        .firstOrNull()
                        ?: ""

                    binding.publicKeyView.setText(publicKey)
                }

                binding.copySecretKeyView.setOnClickListener {
                    copy("age_secret_key", binding.secretKeyView.text?.toString() ?: "")
                }

                binding.copyPublicKeyView.setOnClickListener {
                    copy("age_public_key", binding.publicKeyView.text?.toString() ?: "")
                }
            }

            dialog.show()
        }
    }
}
