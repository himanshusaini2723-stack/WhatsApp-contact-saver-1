package com.example.whatsappcontactsaver

import android.Manifest
import android.app.Activity
import android.content.ContentProviderOperation
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var parsedNumbers: List<String> = emptyList()
    private lateinit var status: TextView
    private lateinit var preview: TextView
    private lateinit var saveButton: Button

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readWhatsAppExport(uri)
    }

    private val permissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val allowed = result[Manifest.permission.READ_CONTACTS] == true &&
                result[Manifest.permission.WRITE_CONTACTS] == true
        if (allowed) refreshPreview() else toast("Contacts permission जरूरी है। Settings में अनुमति दें।")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        ensureContactsPermission()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 48, 40, 40)
            setBackgroundColor(0xFFF7F8FA.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val heading = TextView(this).apply {
            text = "WhatsApp Contact Saver"
            textSize = 25f; setTextColor(0xFF152238.toInt()); gravity = Gravity.CENTER
        }
        content.addView(heading, matchWrap())
        content.addView(TextView(this).apply {
            text = "WhatsApp Export Chat की .txt फाइल चुनें। नंबर जाँचकर H1, H2, H3… नाम से सीधे फोन में सेव होंगे।"
            textSize = 16f; setTextColor(0xFF455468.toInt()); setPadding(0, 24, 0, 24)
        }, matchWrap())
        val choose = Button(this).apply {
            text = "WhatsApp TXT फाइल चुनें"
            setOnClickListener { filePicker.launch(arrayOf("text/plain", "text/*", "application/octet-stream")) }
        }
        content.addView(choose, matchWrap())
        status = TextView(this).apply {
            text = "अभी कोई फाइल नहीं चुनी गई।"
            textSize = 16f; setTextColor(0xFF152238.toInt()); setPadding(0, 24, 0, 12)
        }
        content.addView(status, matchWrap())
        preview = TextView(this).apply {
            textSize = 14f; setTextColor(0xFF455468.toInt()); setPadding(0, 8, 0, 20)
        }
        content.addView(preview, matchWrap())
        saveButton = Button(this).apply {
            text = "सभी नए नंबर Contacts में सेव करें"
            isEnabled = false
            setOnClickListener { saveContacts() }
        }
        content.addView(saveButton, matchWrap())
        content.addView(TextView(this).apply {
            text = "Privacy: फाइल इसी फोन पर पढ़ी जाती है। कोई डेटा सर्वर पर अपलोड नहीं होता। सेव करने से पहले Preview जाँचें।"
            textSize = 12f; setTextColor(0xFF667085.toInt()); setPadding(0, 24, 0, 0)
        }, matchWrap())
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun ensureContactsPermission() {
        val read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!read || !write) permissionRequest.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
        else refreshPreview()
    }

    private fun readWhatsAppExport(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            } ?: throw IllegalStateException("फाइल पढ़ी नहीं जा सकी")
            parsedNumbers = extractNumbers(text)
            status.text = "फाइल पढ़ ली गई। कुल अलग-अलग नंबर: ${parsedNumbers.size}"
            refreshPreview()
        } catch (e: Exception) {
            toast("फाइल पढ़ने में समस्या: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    // Extract phone-like sequences; require 10–15 digits to avoid dates and short message numbers.
    private fun extractNumbers(text: String): List<String> {
        val regex = Regex("(?<![A-Za-z0-9])\\+?[0-9][0-9() .\\-]{7,}[0-9](?![A-Za-z0-9])")
        val found = linkedSetOf<String>()
        regex.findAll(text).forEach { match ->
            val raw = match.value.trim()
            val digits = raw.filter { it.isDigit() }
            if (digits.length in 10..15) {
                val normalized = if (raw.trimStart().startsWith("+")) "+$digits" else digits
                found.add(normalized)
            }
        }
        return found.toList()
    }

    private fun phoneKey(number: String): String {
        val digits = number.filter { it.isDigit() }
        // Treat +91XXXXXXXXXX and XXXXXXXXXX as the same Indian mobile number.
        return if (digits.length == 12 && digits.startsWith("91")) digits.takeLast(10) else digits
    }

    private fun existingPhones(): Set<String> {
        val result = mutableSetOf<String>()
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) if (idx >= 0) result.add(phoneKey(cursor.getString(idx) ?: ""))
        }
        return result
    }

    private fun usedHNumbers(): Set<Int> {
        val used = mutableSetOf<Int>()
        contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val name = if (idx >= 0) cursor.getString(idx) else null
                Regex("(?i)^H(\\d+)$").matchEntire(name?.trim().orEmpty())?.groupValues?.get(1)?.toIntOrNull()?.let { used.add(it) }
            }
        }
        return used
    }

    private fun nextNames(count: Int): List<String> {
        val used = usedHNumbers().toMutableSet()
        val names = mutableListOf<String>()
        var candidate = 1
        repeat(count) {
            while (candidate in used) candidate++
            names.add("H$candidate")
            used.add(candidate)
            candidate++
        }
        return names
    }

    private fun refreshPreview() {
        if (!hasContactsPermission()) return
        if (parsedNumbers.isEmpty()) {
            preview.text = ""
            saveButton.isEnabled = false
            return
        }
        val existing = existingPhones()
        val newOnes = parsedNumbers.filter { phoneKey(it) !in existing }
        val duplicates = parsedNumbers.size - newOnes.size
        val names = nextNames(newOnes.size)
        preview.text = buildString {
            append("नए नंबर: ${newOnes.size}\nपहले से Contacts में: $duplicates\n\nPreview:\n")
            newOnes.take(20).forEachIndexed { i, number -> append("${names[i]}   $number\n") }
            if (newOnes.size > 20) append("…और ${newOnes.size - 20} नंबर")
            if (newOnes.isEmpty()) append("कोई नया नंबर नहीं मिला।")
        }
        saveButton.isEnabled = newOnes.isNotEmpty()
    }

    private fun saveContacts() {
        if (!hasContactsPermission()) { ensureContactsPermission(); return }
        val existing = existingPhones().toMutableSet()
        val newOnes = parsedNumbers.filter { phoneKey(it) !in existing }.distinctBy { phoneKey(it) }
        val names = nextNames(newOnes.size)
        var saved = 0
        newOnes.forEachIndexed { index, number ->
            try {
                val ops = arrayListOf<ContentProviderOperation>()
                ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build())
                ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, names[index]).build())
                ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE).build())
                contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                existing.add(phoneKey(number)); saved++
            } catch (_: Exception) { }
        }
        status.text = "पूरा हुआ: $saved कॉन्टैक्ट सेव हुए।"
        toast("$saved contacts सेव हुए")
        refreshPreview()
    }

    private fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
