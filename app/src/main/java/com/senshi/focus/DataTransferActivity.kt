package com.senshi.focus

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.senshi.focus.databinding.ActivityDataTransferBinding
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DataTransferActivity : BaseActivity() {
    private lateinit var binding: ActivityDataTransferBinding
    private lateinit var coordinator: BackupCoordinator

    private val createDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) {
            toast("先不导出啦，数据还在这里好好保存着")
        } else {
            exportTo(uri)
        }
    }
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFrom(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDataTransferBinding.inflate(layoutInflater)
        setContentView(binding.root)
        coordinator = BackupCoordinator(this)
        binding.dataBackButton.setOnClickListener { finish() }
        binding.exportDataButton.setOnClickListener {
            val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())
            createDocument.launch("许愿机备份-$timestamp.json")
        }
        binding.importDataButton.setOnClickListener {
            openDocument.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
    }

    private fun exportTo(uri: Uri) {
        runCatching {
            contentResolver.openOutputStream(uri, "w")?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(coordinator.exportJson())
            } ?: throw IllegalStateException("这个位置暂时不能写入，请换一个保存位置")
        }.onSuccess {
            binding.dataTransferStatus.text = "备份导出好啦，记得把这个 JSON 文件带到另一台设备哦"
            toast("努力打包好啦")
        }.onFailure { showError(it) }
    }

    private fun importFrom(uri: Uri) {
        runCatching {
            val raw = contentResolver.openInputStream(uri)?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_BACKUP_BYTES) throw BackupFormatException("备份文件超过 10 MB，请选择许愿机导出的 JSON 文件")
                    output.write(buffer, 0, count)
                }
                String(output.toByteArray(), Charsets.UTF_8)
            } ?: throw BackupFormatException("没有读到文件内容，请重新选择备份")
            val data = BackupCodec.decode(raw)
            showImportPreview(data, raw)
        }.onFailure { showError(it) }
    }

    private fun showImportPreview(data: BackupData, raw: String) {
        val summary = coordinator.previewImport(data)
        val activeWarning = if (FocusRepository(this).getActiveFocus() == null) "" else
            "\n\n正在进行的计时会留在本机，不会被备份里的内容替换。"
        MaterialAlertDialogBuilder(this)
            .setTitle("把这些努力合并进来吗？")
            .setMessage(
                "备份中有 ${data.sessions.size} 条专注、${data.projects.size} 个项目、${data.wishes.size} 个愿望和 ${data.redemptions.size} 条兑换明细。\n\n" +
                    "本次将新增 ${summary.addedSessions} 条专注、${summary.addedProjects} 个项目、${summary.addedWishes} 个愿望、${summary.addedRedemptions} 条兑换明细。" +
                    "相同 ID 的记录会跳过，不会删除或覆盖已有数据。$activeWarning",
            )
            .setNegativeButton("先不导入", null)
            .setPositiveButton("确认合并导入") { _, _ -> performImport(raw) }
            .show().also(FontManager::apply)
    }

    private fun performImport(raw: String) {
        runCatching { coordinator.importJson(raw) }
            .onSuccess { summary ->
                binding.dataTransferStatus.text = if (summary.totalAdded == 0) {
                    "这些记录都已经在这里啦，没有重复添加"
                } else {
                    "合并完成，一共新增 ${summary.totalAdded} 项记录"
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle("努力安全到家啦")
                    .setMessage(if (summary.totalAdded == 0) "没有需要新增的重复记录。" else
                        "已经新增 ${summary.addedSessions} 条专注、${summary.addedProjects} 个项目、${summary.addedWishes} 个愿望和 ${summary.addedRedemptions} 条兑换明细。")
                    .setPositiveButton("好呀", null)
                    .show().also(FontManager::apply)
            }
            .onFailure { showError(it) }
    }

    private fun showError(error: Throwable) {
        val message = error.message ?: "文件没有处理好，请重新选择或换一个保存位置"
        binding.dataTransferStatus.text = message
        toast(message)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
    }
}
