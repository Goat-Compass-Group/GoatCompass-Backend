/**
 * Module Analysis: phân tích JD (sau này cả CV), ánh xạ kỹ năng về mã taxonomy.
 * <p>
 * Lát A (hiện tại): dò từ điển taxonomy (tên + alias, không dấu, cụm dài nhất trước), không dùng AI, không lưu JD.
 * Mức yêu cầu lấy theo nghề nhận ra từ JD hoặc nghề người dùng chọn. Độ khớp với hồ sơ tính ở phía hiển thị bằng
 * cùng công thức "mức sẵn sàng" nên khách chưa đăng nhập cũng dùng được.
 * Sau này: bước AI chỉ chọn mã có sẵn trong taxonomy cho câu từ điển không bắt được; lưu lịch sử; sự kiện JdAnalyzed.
 * <p>
 * Đọc taxonomy qua {@link com.goatcompass.taxonomy.api.TaxonomyApi}.
 * Cấu trúc: api / application / domain / infrastructure (Hexagonal + DDD). Xem docs/architecture.md.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Analysis")
package com.goatcompass.analysis;
