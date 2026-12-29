package com.example.weatherforecast.navigation

/**
 * 全应用的路由字符串。
 * 只在这里拼装路径，避免各页面各写一份、参数字面量写错。
 */
object Routes {

    const val LIST = "list"
    const val SEARCH = "search"

    const val ARG_ID = "id"

    /** 详情：必须带 id */
    const val DETAIL = "detail/{id}"

    /** 编辑：不带 id 即新建；带 id 即编辑 */
    const val EDIT = "edit?$ARG_ID={$ARG_ID}"

    /** 新建时用 -1 表示"没有 id"，避免路由里出现可空参数的歧义 */
    const val NEW_ID = -1L

    fun detail(id: Long): String = "detail/$id"

    fun edit(id: Long? = null): String =
        if (id == null || id <= 0L) "edit" else "edit?$ARG_ID=$id"
}
