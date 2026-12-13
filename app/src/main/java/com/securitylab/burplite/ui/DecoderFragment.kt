package com.securitylab.burplite.ui

import android.os.Bundle
import android.util.Base64
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import androidx.fragment.app.Fragment
import com.securitylab.burplite.R
import java.net.URLDecoder
import java.net.URLEncoder

class DecoderFragment : Fragment(R.layout.fragment_decoder) {

    private val modes = listOf("Base64", "URL", "Hex")

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val spinner = view.findViewById<Spinner>(R.id.spinnerMode)
        spinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, modes)

        val etInput = view.findViewById<EditText>(R.id.etInput)
        val etOutput = view.findViewById<EditText>(R.id.etOutput)

        view.findViewById<Button>(R.id.btnEncode).setOnClickListener {
            val text = etInput.text.toString()
            etOutput.setText(try {
                when (modes[spinner.selectedItemPosition]) {
                    "Base64" -> Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
                    "URL" -> URLEncoder.encode(text, "UTF-8")
                    else -> text.toByteArray().joinToString("") { "%02x".format(it) }
                }
            } catch (e: Exception) { "خطأ: ${e.message}" })
        }

        view.findViewById<Button>(R.id.btnDecode).setOnClickListener {
            val text = etInput.text.toString()
            etOutput.setText(try {
                when (modes[spinner.selectedItemPosition]) {
                    "Base64" -> String(Base64.decode(text, Base64.NO_WRAP))
                    "URL" -> URLDecoder.decode(text, "UTF-8")
                    else -> text.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8)
                }
            } catch (e: Exception) { "خطأ: ${e.message}" })
        }
    }
}
