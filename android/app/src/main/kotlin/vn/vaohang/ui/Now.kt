package vn.vaohang.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import vn.vaohang.core.MinuteTick
import java.time.ZonedDateTime

/** Nguồn giờ duy nhất của giao diện: giờ thật trên máy; ảnh chụp thử thì thay bằng giờ cố định. */
val LocalNowSource = staticCompositionLocalOf<() -> ZonedDateTime> { { ZonedDateTime.now() } }

/** Giờ hiện tại, tự đọc lại ở đầu mỗi phút. Chỉ chạy khi màn hình đang hiện; quay lại app thì đọc ngay. */
@Composable
fun rememberNow(): ZonedDateTime {
    val source = LocalNowSource.current
    val owner = LocalLifecycleOwner.current
    var now by remember(source) { mutableStateOf(source()) }
    LaunchedEffect(source, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = source()
                delay(MinuteTick.millisToNext(now.toLocalTime()))
            }
        }
    }
    return now
}
