/**
 * Module Profile: hồ sơ nghề nghiệp của người dùng đã đăng nhập.
 * <ul>
 *   <li>Hồ sơ kỹ năng: mức 0–4 ở từng kỹ năng (hiện chỉ do người dùng tự đánh giá), gộp được dữ liệu từ trình
 *       duyệt lúc chưa đăng nhập theo quy tắc "lấy mức đánh giá mới nhất".</li>
 *   <li>Nghề mục tiêu: 1–3 nghề người dùng nhắm tới, có thứ tự ưu tiên.</li>
 * </ul>
 * Sau này: CV, chứng chỉ đang có (mức suy ra có nguồn riêng, không ghi đè mức tự đánh giá).
 * <p>
 * Kỹ năng và nghề tham chiếu bằng mã taxonomy, kiểm tra qua {@link com.goatcompass.taxonomy.api.TaxonomyApi}.
 * Module khác (analysis, roadmap) đọc hồ sơ qua {@link com.goatcompass.profile.api.ProfileApi}.
 * Cấu trúc: api / application / domain / infrastructure (Hexagonal + DDD). Xem docs/architecture.md.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Profile")
package com.goatcompass.profile;
