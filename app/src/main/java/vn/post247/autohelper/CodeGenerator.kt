package vn.post247.autohelper

object CodeGenerator {
    /**
     * Sinh danh sách mã theo quy tắc:
     * - Mã đầu tiên: mã chính (ví dụ: 12345678)
     * - Các mã kiện tiếp theo: mã chính + dấu phân cách + số tăng dần từ startIndex (mặc định 2)
     *   ví dụ: 12345678/2, 12345678/3, ...
     */
    fun generate(
        rawBaseCode: String,
        totalPackages: Int,
        separator: String = "/",
        startIndex: Int = 2
    ): List<String> {
        val base = rawBaseCode.replace(Regex("\\s+"), "")
        if (base.isEmpty()) return emptyList()

        val count = totalPackages.coerceIn(1, 500)
        val sep = separator.ifEmpty { "/" }
        val firstSuffix = startIndex.coerceAtLeast(1)

        val result = ArrayList<String>(count)
        result.add(base)
        for (i in 1 until count) {
            result.add("$base$sep${firstSuffix + i - 1}")
        }
        return result
    }
}
