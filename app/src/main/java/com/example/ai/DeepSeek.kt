package com.example.ai

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object DeepSeek {
    const val MODEL = "deepseek-flash"

    fun request(prompt: String): String {
        val contract = SYSTEM_INSTRUCTION + """
            只返回 JSON 对象，不要 Markdown。格式示例
            {"parsedSummary":"摘要","actions":[{"type":"transfer_cage","summary":"调笼","payload":{"mouseIds":["001"],"targetCage":"E1"},"needsClarification":false,"missingFields":[]}]}
            不得编造编号或补充用户没有要求的操作。
        """
        return JSONObject().put("model", MODEL).put("stream", false)
            .put("thinking", JSONObject().put("type", "disabled"))
            .put("response_format", JSONObject().put("type", "json_object"))
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", contract))
                .put(JSONObject().put("role", "user").put("content", prompt))).toString()
    }

    suspend fun complete(prompt: String, key: String): String = withContext(Dispatchers.IO) {
        check(!BuildConfig.OFFLINE_ONLY)
        require(key.isNotBlank() && key.none { it.isWhitespace() } && !prompt.contains(key))
        val connection = URL("https://api.deepseek.com/chat/completions").openConnection() as HttpsURLConnection
        try {
            connection.apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 10000
                readTimeout = 30000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("Content-Type", "application/json")
            }
            connection.outputStream.use { it.write(request(prompt).toByteArray()) }
            check(connection.responseCode == 200)
            val body = connection.inputStream.bufferedReader().use { reader ->
                val buf = CharArray(4096)
                buildString {
                    while (true) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        require(length + n <= 262144)
                        append(buf, 0, n)
                    }
                }
            }
            JSONObject(body).getJSONArray("choices").getJSONObject(0).also {
                require(it.getString("finish_reason") == "stop")
            }.getJSONObject("message").getString("content").also { require(!it.contains(key)) }
        } finally {
            connection.disconnect()
        }
    }
}
