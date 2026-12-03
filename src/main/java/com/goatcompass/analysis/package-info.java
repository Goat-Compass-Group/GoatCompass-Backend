/**
 * Module Analysis: phân tích JD (sau này cả CV), ánh xạ yêu cầu về mã taxonomy.
 * <p>
 * Cần đăng nhập. Mỗi lượt: LLM đọc JD và đối chiếu danh mục taxonomy (nếu đã cấu hình app.ai.llm), rồi gộp với lượt
 * dò từ điển (tên + alias, không dấu, cụm dài nhất trước). Mục AI đưa ra phải kèm câu trích có thật trong JD. Mục
 * chưa có trong taxonomy được thêm ở trạng thái "chưa kiểm duyệt" qua
 * {@link com.goatcompass.taxonomy.api.TaxonomyDiscoveryApi} (có lọc trùng). Không lưu JD.
 * <p>
 * Mức yêu cầu: AI đọc từ JD → mức nghề dùng để so → mặc định "Làm được việc". Độ khớp với hồ sơ tính ở phía hiển
 * thị bằng cùng công thức "mức sẵn sàng". Sau này: lưu lịch sử, sự kiện JdAnalyzed, CV.
 * <p>
 * Đọc taxonomy qua {@link com.goatcompass.taxonomy.api.TaxonomyApi}.
 * Cấu trúc: api / application / domain / infrastructure (Hexagonal + DDD). Xem docs/architecture.md.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Analysis")
package com.goatcompass.analysis;
