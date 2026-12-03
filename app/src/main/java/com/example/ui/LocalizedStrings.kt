package com.example.ui

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.core.AppLanguage
import java.util.Locale

val LocalAppResources = staticCompositionLocalOf<Resources> {
    error("LocalAppResources not provided")
}

@Composable
fun ProvideLocalizedResources(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val localizedResources = remember(baseContext, language) {
        val locale = Locale(language.code)
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocale(locale)
        }
        baseContext.createConfigurationContext(config).resources
    }
    CompositionLocalProvider(LocalAppResources provides localizedResources) {
        content()
    }
}

@Composable
fun str(@StringRes id: Int, vararg args: Any): String {
    val res = LocalAppResources.current
    return if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
}

@Composable
fun resolveJobDetailMessage(detailCode: String?): String? {
    if (detailCode.isNullOrBlank()) return null
    val parts = detailCode.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val translated = parts.map { code ->
        when {
            code == "PASSWORD_PROTECTED" -> str(R.string.err_password_protected)
            code == "FILE_NOT_FOUND" || code == "NO_ACCESS" -> str(R.string.err_file_not_found)
            code == "CORRUPTED" -> str(R.string.err_corrupted_file)
            code == "WRITE_FAILED" -> str(R.string.err_write_failed)
            code == "CONFLICT_SKIPPED" -> str(R.string.err_conflict_skipped)
            code == "CLAMPED_65535" -> str(R.string.warn_clamped_65535)
            code == "TARGET_UNREACHABLE" -> str(R.string.warn_target_size_unreachable)
            code == "NOT_IMAGE" -> str(R.string.status_not_image)
            code.startsWith("UNSUPPORTED:") -> str(R.string.err_unsupported_format, code.substringAfter(":"))
            code.startsWith("PIXEL_LIMIT:") -> {
                val mp = code.substringAfter(":").toIntOrNull() ?: 200
                str(R.string.err_pixel_limit, mp)
            }
            else -> code
        }
    }
    return translated.joinToString(" • ")
}
