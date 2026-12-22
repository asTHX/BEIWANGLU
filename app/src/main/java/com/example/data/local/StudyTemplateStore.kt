package com.example.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class StudyTaskTemplate(
    val id: String,
    val title: String,
    val defaultCategory: String,
    val defaultDays: Int,
    val steps: List<String>,
    val isBuiltIn: Boolean = false
)

/**
 * Local-first persistence for reusable campus SOP task templates using SharedPreferences + JSON
 * so existing Room database schemas remain untouched.
 */
object StudyTemplateStore {
    private const val PREFS_NAME = "campus_study_templates_prefs"
    private const val KEY_TEMPLATES_JSON = "templates_json_v1"

    private fun builtInTemplates(): List<StudyTaskTemplate> = listOf(
        StudyTaskTemplate(
            id = "tpl_lab_report",
            title = "实验报告收尾",
            defaultCategory = "科研实验",
            defaultDays = 3,
            steps = listOf(
                "整理实验数据",
                "核对排版格式",
                "导出 PDF 检查",
                "按“学号+姓名”重命名",
                "平台提交"
            ),
            isBuiltIn = true
        ),
        StudyTaskTemplate(
            id = "tpl_course_paper",
            title = "课程论文提交",
            defaultCategory = "课程作业",
            defaultDays = 7,
            steps = listOf(
                "完成正文终稿",
                "核对参考文献格式",
                "查重与降重",
                "排版定稿",
                "提交系统"
            ),
            isBuiltIn = true
        ),
        StudyTaskTemplate(
            id = "tpl_group_presentation",
            title = "小组汇报准备",
            defaultCategory = "课程作业",
            defaultDays = 5,
            steps = listOf(
                "汇总成员资料",
                "制作精简 PPT",
                "撰写演讲逐字稿",
                "计时预演排练"
            ),
            isBuiltIn = true
        )
    )

    fun loadTemplates(context: Context): List<StudyTaskTemplate> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TEMPLATES_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = builtInTemplates()
            saveTemplates(context, defaults)
            return defaults
        }
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<StudyTaskTemplate>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val title = obj.optString("title").trim()
                if (title.isEmpty()) continue
                val category = obj.optString("defaultCategory").trim().ifEmpty { "课程作业" }
                val days = obj.optInt("defaultDays", 5).coerceIn(1, 90)
                val isBuiltIn = obj.optBoolean("isBuiltIn", false)
                val stepsArr = obj.optJSONArray("steps")
                val steps = mutableListOf<String>()
                if (stepsArr != null) {
                    for (j in 0 until stepsArr.length()) {
                        val step = stepsArr.optString(j).trim()
                        if (step.isNotEmpty()) steps.add(step)
                    }
                }
                if (steps.isEmpty()) continue
                list.add(
                    StudyTaskTemplate(
                        id = id,
                        title = title,
                        defaultCategory = category,
                        defaultDays = days,
                        steps = steps,
                        isBuiltIn = isBuiltIn
                    )
                )
            }
            list
        }.getOrElse {
            builtInTemplates()
        }
    }

    fun saveTemplates(context: Context, templates: List<StudyTaskTemplate>) {
        val arr = JSONArray()
        templates.forEach { tpl ->
            val cleanSteps = tpl.steps.map { it.trim() }.filter { it.isNotEmpty() }
            if (tpl.title.isNotBlank() && cleanSteps.isNotEmpty()) {
                val obj = JSONObject().apply {
                    put("id", tpl.id)
                    put("title", tpl.title.trim().take(40))
                    put("defaultCategory", tpl.defaultCategory.trim().ifEmpty { "课程作业" })
                    put("defaultDays", tpl.defaultDays.coerceIn(1, 90))
                    put("isBuiltIn", tpl.isBuiltIn)
                    val stepsArr = JSONArray()
                    cleanSteps.forEach { stepsArr.put(it.take(50)) }
                    put("steps", stepsArr)
                }
                arr.put(obj)
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TEMPLATES_JSON, arr.toString())
            .apply()
    }

    fun resetBuiltIns(context: Context): List<StudyTaskTemplate> {
        val existingCustom = loadTemplates(context).filter { !it.isBuiltIn }
        val merged = builtInTemplates() + existingCustom
        saveTemplates(context, merged)
        return merged
    }
}
