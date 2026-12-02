/**
 * Aggregate root của profile:
 * <ul>
 *   <li>{@link com.goatcompass.profile.domain.model.aggregate.SkillProfile}: mức của người dùng ở từng kỹ năng.</li>
 *   <li>{@link com.goatcompass.profile.domain.model.aggregate.CareerTargets}: 1–3 nghề người dùng nhắm tới.</li>
 * </ul>
 * Hai aggregate tách nhau để đổi mục tiêu không phải tải/ghi lại cả hồ sơ kỹ năng.
 */
package com.goatcompass.profile.domain.model.aggregate;
