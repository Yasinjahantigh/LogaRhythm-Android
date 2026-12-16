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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Speed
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
        icon = Icons.Filled.Devices,
        titleEn = "Multi-Device Sync & Continue Here",
        titleFa = "همگام‌سازی دستگاه‌ها و ادامه در این دستگاه",
        descEn = "Create a sync room and pair your phone with a QR code or an 8-character code (valid for 10 minutes, up to 6 devices). Control your phone from the PC, or take over with Continue Here at the exact position.",
        descFa = "اتاق سینک بسازید و گوشی را با کد QR یا کد ۸ کاراکتری وصل کنید (اعتبار ۱۰ دقیقه، حداکثر ۶ دستگاه). پخش گوشی را از دسکتاپ کنترل کنید یا با Continue Here از همان ثانیه ادامه دهید.",
        whereEn = "Sidebar → Sync & Jam → Devices · Full Player header · Mini Player → Devices",
        whereFa = "منوی کناری ← سینک و لایو جم ← دستگاه‌ها · بالای پلیر · مینی‌پلیر ← دستگاه‌ها"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Radio,
        titleEn = "Live Jam",
        titleFa = "لایو جم",
        descEn = "Listen together in sync. Anyone can take DJ control, and if a track is missing you get its cover and synced lyrics with Download & Auto-Play — or skip to a song everyone has.",
        descFa = "همگام با هم موسیقی گوش دهید. هر کسی می‌تواند کنترل DJ را بگیرد و اگر آهنگی را نداشته باشید، کاور و متن همگام می‌بینید و با «دانلود و پخش خودکار» به جم می‌پیوندید — یا به آهنگ مشترک بعدی بروید.",
        whereEn = "Sidebar → Sync & Jam → Live Jam · Full Player header",
        whereFa = "منوی کناری ← سینک و لایو جم ← لایو جم · بالای پلیر"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.LibraryMusic,
        titleEn = "Library Compare, Missing Tracks & Peer Playlists",
        titleFa = "مقایسه کتابخانه، کمبودها و پلی‌لیست دستگاه دیگر",
        descEn = "See what the other devices have, download everything you are missing in one click, import their playlists, and pick up their recent listening history.",
        descFa = "ببینید دستگاه‌های دیگر چه آهنگ‌هایی دارند، همه کمبودها را با یک کلیک دانلود کنید، پلی‌لیست‌هایشان را ایمپورت کنید و تاریخچه پخش مشترک را ببینید.",
        whereEn = "Sidebar → Sync & Jam → Library",
        whereFa = "منوی کناری ← سینک و لایو جم ← کتابخانه"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Cloud,
        titleEn = "Cloud Account & Recovery Code",
        titleFa = "حساب ابری و کد بازیابی",
        descEn = "Optional account with no password: a recovery code keeps playlists, favorites, stats and Mood/Vibe tags in sync. Choose what to share, or point the app at your own Cloudflare Worker.",
        descFa = "حساب اختیاری بدون رمز عبور: با کد بازیابی، پلی‌لیست‌ها، محبوب‌ها، آمار و تگ‌های Mood/Vibe همگام می‌شوند. انتخاب کنید چه چیزی به اشتراک برود یا آدرس Worker خودتان را بدهید.",
        whereEn = "Sidebar → Settings → Offline-First Cloud Account · Sync Configuration",
        whereFa = "منوی کناری ← تنظیمات ← حساب ابری (Offline-First) · تنظیمات سینک"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.PictureInPictureAlt,
        titleEn = "Floating Mini Player & Floating Lyrics",
        titleFa = "مینی‌پلیر شناور و متن شناور",
        descEn = "Pop out an always-on-top mini player, drag its corner to resize it, and open a separate floating lyrics window from inside it. Both remember their size and position.",
        descFa = "مینی‌پلیر همیشه در بالا را باز کنید، با کشیدن گوشه اندازه‌اش را تغییر دهید و از داخل آن پنجره متن شناور را باز کنید. هر دو اندازه و مکان خود را یادشان می‌ماند.",
        whereEn = "Full Player header / Mini Player → Floating icon → Floating Lyrics",
        whereFa = "بالای پلیر / مینی‌پلیر ← آیکون شناور ← متن شناور"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Lyrics,
        titleEn = "Synced Lyrics, Sources, Timing Offset & Translation",
        titleFa = "متن همگام، منابع، تنظیم زمان‌بندی و ترجمه",
        descEn = "Fetch community synced lyrics first, fall back to web providers with candidates, nudge the timing by 0.1s, translate into eight languages, and share lyrics you sync on-device.",
        descFa = "اول متن‌های همگام کاربران را بگیرید و در صورت نبودشان از منابع وب با گزینه‌های پیشنهادی استفاده کنید، زمان‌بندی را با گام ۰.۱ ثانیه تنظیم کنید، به هشت زبان ترجمه کنید و متن‌های همگام‌شده روی دستگاه را به اشتراک بگذارید.",
        whereEn = "Full Player → Lyrics tab",
        whereFa = "پلیر کامل ← تب متن آهنگ"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.AutoAwesome,
        titleEn = "Karaoke Mode & Instrumental Breaks",
        titleFa = "حالت کارائوکه و بخش‌های بی‌کلام",
        descEn = "Go full screen with large synced lines and animated dots during instrumental breaks.",
        descFa = "تمام‌صفحه با خط‌های بزرگ متن همگام و انیمیشن بخش‌های بی‌کلام.",
        whereEn = "Full Player header → Karaoke Mode",
        whereFa = "بالای پلیر ← حالت کارائوکه تمام‌صفحه"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.CloudDownload,
        titleEn = "Downloader, Spotify Import & History",
        titleFa = "دانلودر، ایمپورت اسپاتیفای و تاریخچه",
        descEn = "Search RadioJavan, JioSaavn, iTunes and Deezer, or paste a direct link — yt-dlp sets itself up for YouTube, SoundCloud and Bandcamp. Tracks arrive tagged with cover art, and failed downloads can be retried in one click.",
        descFa = "در RadioJavan، JioSaavn، iTunes و Deezer جستجو کنید یا لینک مستقیم بدهید — yt-dlp خودش برای یوتیوب، ساندکلاد و بندکمپ آماده می‌شود. آهنگ‌ها با تگ و کاور می‌آیند و دانلودهای ناموفق با یک کلیک دوباره امتحان می‌شوند.",
        whereEn = "Sidebar → Download → Search & Direct / Spotify Playlist / Downloads",
        whereFa = "منوی کناری ← دانلود ← جستجو و لینک / پلی‌لیست اسپاتیفای / تاریخچه دانلود"
    ),
    DesktopGuideItem(
        icon = Icons.AutoMirrored.Filled.QueueMusic,
        titleEn = "Smart Mixes & Daily Mixes",
        titleFa = "میکس‌های هوشمند و میکس‌های روزانه",
        descEn = "Thirteen mixes built from your own library — For You, Rediscover, Fresh & Unplayed, No-Skip Flow and more — plus three Daily Mixes that rotate with what you play.",
        descFa = "سیزده میکس از روی کتابخانه خودتان — برای شما، کشف دوباره، تازه و نشنیده، جریان بدون اسکیپ و بیشتر — به‌علاوه سه میکس روزانه که با سلیقه‌تان می‌چرخند.",
        whereEn = "Sidebar → Smart Mixes · Home",
        whereFa = "منوی کناری ← میکس هوشمند · صفحه اصلی"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Folder,
        titleEn = "Library, Playlists & Filters",
        titleFa = "کتابخانه، پلی‌لیست و فیلترها",
        descEn = "Browse songs, albums, artists, folders, playlists and favorites with instant search. Hide folders or tracks you do not want, keep a whitelist, and skip anything shorter than a length you choose.",
        descFa = "آهنگ‌ها، آلبوم‌ها، هنرمندان، پوشه‌ها، پلی‌لیست‌ها و محبوب‌ها را با جستجوی فوری مرور کنید. پوشه‌ها یا آهنگ‌های ناخواسته را مخفی کنید، لیست سفید بسازید و فایل‌های کوتاه‌تر از مدت دلخواه را نادیده بگیرید.",
        whereEn = "Sidebar → Library (Ctrl+F) · Settings → Hidden Folders & Library Filters",
        whereFa = "منوی کناری ← کتابخانه (Ctrl+F) · تنظیمات ← پوشه‌های مخفی و فیلتر کتابخانه"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Edit,
        titleEn = "Tag & Lyrics Editor with Mood/Vibe",
        titleFa = "ویرایشگر تگ و لیریک با Mood/Vibe",
        descEn = "Fix title, artist and album, add Mood and Vibe tags, and paste or edit LRC lyrics — saved straight into the file tags.",
        descFa = "عنوان، هنرمند و آلبوم را اصلاح کنید، تگ Mood و Vibe بدهید و متن یا LRC را ویرایش کنید — همه مستقیم در تگ فایل ذخیره می‌شود.",
        whereEn = "Full Player header → Edit · Track menu → Edit Tags",
        whereFa = "بالای پلیر ← ویرایش · منوی آهنگ ← ویرایش تگ‌ها"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.BarChart,
        titleEn = "Combined Listening Statistics",
        titleFa = "آمار شنیدن یکپارچه",
        descEn = "Total time, completed plays, peak hour and device share, with top songs, artists, albums and recent listens — merged with your paired phone.",
        descFa = "مجموع زمان، پخش‌های کامل، ساعت اوج و سهم دستگاه‌ها، به‌همراه برترین آهنگ‌ها، هنرمندان، آلبوم‌ها و تاریخچه پخش — ترکیب‌شده با گوشی متصل.",
        whereEn = "Sidebar → Statistics",
        whereFa = "منوی کناری ← آمار شنیدن"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Speed,
        titleEn = "Speed, Sleep Timer & Smooth Fade",
        titleFa = "سرعت، تایمر خواب و محوشدن نرم",
        descEn = "Play at 0.85x to 1.25x on MP3, M4A, AAC and WAV, set a sleep timer, fade smoothly between songs, show 10-second seek buttons, and keep playing in the tray when the window closes.",
        descFa = "روی فایل‌های MP3، M4A، AAC و WAV با سرعت ۰.۸۵ تا ۱.۲۵ برابر پخش کنید، تایمر خواب بگذارید، بین آهنگ‌ها نرم محو شوید، دکمه‌های ۱۰ ثانیه را نشان دهید و با بستن پنجره پخش را در سینی سیستم ادامه دهید.",
        whereEn = "Full Player → speed chips · Settings → Sleep Timer",
        whereFa = "پلیر کامل ← دکمه‌های سرعت · تنظیمات ← تایمر خواب"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Palette,
        titleEn = "Themes, Persian (RTL) & Fonts",
        titleFa = "تم‌ها، فارسی (راست‌به‌چپ) و فونت",
        descEn = "Ten curated palettes, OLED Black, colors taken from the album art, light/dark/system modes, seven font pairings and adjustable corner roundness — with a full Persian and English interface.",
        descFa = "ده پالت آماده، مشکی OLED، رنگ‌بندی از کاور آهنگ، حالت روشن/تیره/سیستم، هفت ترکیب فونت و گردی گوشه‌ها — با رابط کامل فارسی و انگلیسی.",
        whereEn = "Sidebar → Settings → Appearance & Language",
        whereFa = "منوی کناری ← تنظیمات ← ظاهر و زبان"
    ),
    DesktopGuideItem(
        icon = Icons.Filled.Keyboard,
        titleEn = "System Tray, Taskbar & Shortcuts",
        titleFa = "سینی سیستم، تسک‌بار و میان‌برها",
        descEn = "Control playback from the system tray or the Windows taskbar buttons, and work faster with Space, Ctrl+P, Ctrl+arrows, Ctrl+M, Ctrl+B, Ctrl+L, Ctrl+F and Ctrl+1 to 7.",
        descFa = "پخش را از سینی سیستم یا دکمه‌های تسک‌بار ویندوز کنترل کنید و با Space، Ctrl+P، کلیدهای جهت‌نما با Ctrl، Ctrl+M، Ctrl+B، Ctrl+L، Ctrl+F و Ctrl+1 تا 7 سریع‌تر کار کنید.",
        whereEn = "System tray · Taskbar thumbnail buttons · Keyboard",
        whereFa = "سینی سیستم · دکمه‌های تسک‌بار · صفحه‌کلید"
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
