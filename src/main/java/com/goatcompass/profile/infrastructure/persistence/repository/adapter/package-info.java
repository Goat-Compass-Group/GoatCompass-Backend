/**
 * Adapter hiện thực port {@code domain.repository} bằng JPA repository. Lưu aggregate theo kiểu so khác biệt:
 * dòng còn trong aggregate thì cập nhật, dòng mới thì thêm, dòng không còn thì xoá.
 */
package com.goatcompass.profile.infrastructure.persistence.repository.adapter;
