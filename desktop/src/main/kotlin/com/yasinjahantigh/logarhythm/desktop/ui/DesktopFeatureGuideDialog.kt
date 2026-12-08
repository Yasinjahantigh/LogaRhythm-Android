package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yasinjahantigh.logarhythm.desktop.i18n.DesktopStrings

private data class DesktopGuideItem(
    val icon: ImageVector,
    val titleEn: String,
    val titleFa: String,
    val descEn: String,
    val descFa: String,
    val whereEn: String,
    val whereFa: String
)

private val DESKTOP_GUIDE_ITEMS = listOf(
    DesktopGuideItem(
        icon = Icons.Filled.Radio,
        titleEn = "Live Jam & Multi-Device Sync",
        titleFa = "لایو جم و همگام‌سازی دستگاه‌ها",
        descEn = "Listen in real-time sync with your phone or other computers. Missing a Jam track? Enjoy cover + synced lyrics automatically or download it in one click.",
        descFa = "هم‌زمان با گوشی یا کامپیوترهای دیگر موسیقی گوش دهید. اگر آهنگی در جم ندارید، کاور و متن همگام خودکار نمایش داده می‌شود یا با یک کلیک دانلود می‌کنید.",
        whereEn = "Sidebar → Sync & Jam · Full Player Header",
        whereFa = "منوی کناری ← همگام‌سازی و جم · بالای پلیر"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Laptop,
        titleEn = "Remote Connect & Playback Handoff",
        titleFa = "کنترل از راه دور و انتقال پخش",
        descEn = "Control your phone's playback directly from your PC or hand off listening between devices without losing your spot.",
        descFa = "پخش گوشی را مستقیم از دسکتاپ کنترل کنید یا پخش را بدون قطع شدن بین گوشی و کامپیوتر جابه‌جا کنید.",
        whereEn = "Mini Player / Full Player → Device Switcher Pill",
        whereFa = "مینی‌پلیر / پلیر بزرگ ← دکمه تغییر دستگاه"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.PictureInPictureAlt,
        titleEn = "Resizable Floating Mini Player & Floating Lyrics",
        titleFa = "مینی‌پلیر شناور با تغییر اندازه و متن شناور",
        descEn = "Pop out a compact always-on-top mini player, drag its corner to resize dynamically, and toggle a floating lyrics pill over any window.",
        descFa = "مینی‌پلیر همیشه در بالا را باز کنید، با کشیدن گوشه اندازه آن را تغییر دهید و پنجره متن شناور را روی هر برنامه‌ای ببینید.",
        whereEn = "Full Player Header / Mini Player → Floating Icon",
        whereFa = "بالای پلیر بزرگ / مینی‌پلیر ← آیکون پنجره شناور"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Lyrics,
        titleEn = "Ambient Karaoke Stage & Instrumental Breaks",
        titleFa = "حالت کارائوکه تمام‌صفحه و بخش‌های بی‌کلام",
        descEn = "Switch to distraction-free Karaoke stage with animated instrumental break dots, live synced lyrics, and one-click translation.",
        descFa = "در حالت کارائوکه تمام‌صفحه از متن همگام، انیمیشن بخش‌های بی‌کلام و ترجمه فوری لذت ببرید.",
        whereEn = "Full Player Header → Karaoke / Translate Icons",
        whereFa = "بالای پلیر بزرگ ← آیکون کارائوکه / ترجمه"
    ),
    DesktopGuideItem(
        icon = Icons.AutoMirrored.Filled.QueueMusic,
        titleEn = "Smart Mixes & Endless Queue",
        titleFa = "میکس‌های هوشمند و صف بی‌پایان",
        descEn = "Automatic Daily Mixes, Rediscover, Unplayed & Fresh, and Mood Mixes built directly from your local library.",
        descFa = "میکس‌های روزانه، دوباره کشف کن، تازه‌های شنیده‌نشده و میکس‌های حال‌وهوا بر اساس آرشیو شما.",
        whereEn = "Sidebar → Smart Mixes · Home",
        whereFa = "منوی کناری ← میکس‌های هوشمند · خانه"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.CloudDownload,
        titleEn = "Built-in Downloader & Tag Editor",
        titleFa = "دانلودر داخلی و ویرایشگر تگ",
        descEn = "Download tracks with embedded metadata and cover art, and edit track tags right from the Full Player.",
        descFa = "آهنگ‌ها را با کاور و مشخصات کامل دانلود کنید و تگ‌ها را مستقیم از پلیر ویرایش نمایید.",
        whereEn = "Sidebar → Downloads · Full Player → Edit Icon",
        whereFa = "منوی کناری ← دانلودها · پلیر بزرگ ← آیکون ویرایش"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.BarChart,
        titleEn = "Listening Stats & Cross-Device History",
        titleFa = "آمار گوش دادن و تاریخچه مشترک",
        descEn = "Track your listening time, top artists, and recent playback history synced across your paired devices.",
        descFa = "زمان گوش دادن، خواننده‌های برتر و تاریخچه پخش همگام‌شده بین دستگاه‌ها را ببینید.",
        whereEn = "Sidebar → Stats · Sync",
        whereFa = "منوی کناری ← آمار · همگام‌سازی"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Translate,
        titleEn = "Custom Themes, RTL Persian & Fonts",
        titleFa = "تم‌های رنگی، زبان فارسی و فونت دلخواه",
        descEn = "Adaptive artwork colors, Material presets, dark/light modes, and full Persian (RTL) + English UI support.",
        descFa = "رنگ‌بندی هوشمند از کاور آهنگ، تم‌های متنوع، حالت روشن/تیره و پشتیبانی کامل از فارسی و انگلیسی.",
        whereEn = "Sidebar → Settings",
        whereFa = "منوی کناری ← تنظیمات"
    )
)

@Composable
fun DesktopFeatureGuideDialog(
    strings: DesktopStrings,
    isPersian: Boolean,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
            shadowElevation = 16.dp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = cs.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.featureGuideTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.featureGuideSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = strings.close)
                    }
                }

                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DESKTOP_GUIDE_ITEMS.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceContainerHigh,
                            border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cs.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(item.icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(19.dp))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isPersian) item.titleFa else item.titleEn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isPersian) item.descFa else item.descEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isPersian) item.whereFa else item.whereEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.close)
                }
            }
        }
    }
}
