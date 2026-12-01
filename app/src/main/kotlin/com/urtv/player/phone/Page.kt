package com.urtv.player.phone

/** The tiny bilingual (Arabic first) page served to the phone. No script, no external resources. */
object Page {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun wrap(body: String) = """<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>UrTV</title><style>
/* UrTV docs/design/THEME.md §6: the family's soft dark (this page has no switch, so it is always the soft dark) */
:root{--bg:#1e2126;--card:rgba(42,46,53,.86);--line:rgba(255,255,255,.16);--text:#eef0f2;--dim:#c4c9d0;--warn:#ffc2b3;--focus:#eef0f2;--on-focus:#1e2126;--radius:16px;--ring:3px}
body{margin:0;background:var(--bg);color:var(--text);font:18px/1.6 system-ui,sans-serif;padding:20px}
main{max-width:520px;margin:auto}h1{font-size:26px;margin:0 0 4px}p.s{color:var(--dim);margin:0 0 18px}
label{display:block;margin:14px 0 4px}small{color:var(--dim)}.en{display:block;color:var(--dim);font-size:14px;font-weight:400;margin-top:1px}button .en{color:var(--on-focus)}
input{width:100%;box-sizing:border-box;font:inherit;padding:12px;border-radius:14px;border:1px solid var(--line);background:var(--card);color:var(--text);direction:ltr;text-align:left}
fieldset{border:1px solid var(--line);border-radius:var(--radius);margin:18px 0;padding:6px 14px 14px;background:var(--card)}legend{color:var(--text);padding:0 6px}
button{width:100%;margin-top:18px;font:inherit;font-weight:600;padding:14px;border:0;border-radius:14px;background:var(--focus);color:var(--on-focus)}
:focus-visible{outline:var(--ring) solid var(--focus);outline-offset:2px}
.e{background:var(--card);border:1px solid var(--line);color:var(--warn);border-radius:14px;padding:10px 14px;margin:12px 0}
</style></head><body><main>$body</main></body></html>"""

    /** Arabic first, English underneath in a smaller, dimmer line (hierarchy instead of a separator character). */
    private fun bi(ar: String, en: String) = "$ar<span class=\"en\">$en</span>"

    fun codeForm(error: Boolean) = wrap("""<h1>UrTV</h1><p class="s">${bi("أدخل الرمز الظاهر على التلفاز", "Enter the code shown on the TV")}</p>
${if (error) "<div class=\"e\">" + bi("الرمز غير صحيح", "Wrong code") + "</div>" else ""}
<form method="get" action="/"><input name="c" inputmode="numeric" maxlength="6" autocomplete="off" autofocus placeholder="000000"><button>${bi("متابعة", "Continue")}</button></form>""")

    fun form(code: String, error: Boolean = false) = wrap("""<h1>${bi("إضافة قائمة", "Add a playlist")}</h1>
<p class="s">${bi("املأ أحد القسمين", "Fill one of the two sections")}</p>
${if (error) "<div class=\"e\">" + bi("أكمل الرابط أو بيانات الخادم", "Enter a URL or server details") + "</div>" else ""}
<form method="post" action="/add"><input type="hidden" name="c" value="${esc(code)}">
<label>${bi("الاسم (اختياري)", "Name (optional)")}</label><input name="name" maxlength="60">
<fieldset><legend>M3U</legend><label>${bi("الرابط", "URL")}</label><input name="url" type="url" placeholder="https://"></fieldset>
<fieldset><legend>Xtream</legend><label>${bi("الخادم", "Server")}</label><input name="server" placeholder="http://host:port">
<label>${bi("المستخدم", "Username")}</label><input name="user" autocapitalize="none" autocomplete="off">
<label>${bi("كلمة المرور", "Password")}</label><input name="pass" type="password" autocomplete="off"></fieldset>
<label>${bi("دليل البرامج XMLTV (اختياري)", "XMLTV guide URL (optional)")}</label><input name="epg" type="url" placeholder="https://">
<button>${bi("إرسال إلى التلفاز", "Send to TV")}</button></form>""")

    fun done() = wrap("""<h1>${bi("تم الإرسال", "Done")}</h1><p class="s">${bi("تم الأمر، ويمكنك إغلاق هذه الصفحة.", "All set. You can close this page.")}</p>""")

    fun backup(code: String) = wrap("""<h1>${bi("نسخة احتياطية", "Backup")}</h1><p class="s">${bi("نزّل الملف المشفّر واحفظه. كلمة المرور التي اخترتها على التلفاز مطلوبة لفتحه.", "Download the encrypted file and keep it. You need the passphrase you chose on the TV to open it.")}</p>
<form method="get" action="/backup"><input type="hidden" name="c" value="${esc(code)}"><button>${bi("تنزيل النسخة", "Download backup")}</button></form>""")

    fun restore(code: String, error: Boolean = false) = wrap("""<h1>${bi("استعادة نسخة", "Restore a backup")}</h1><p class="s">${bi("اختر ملف النسخة الاحتياطية. ستُطلب منك كلمة المرور على التلفاز.", "Choose the backup file. The TV will then ask for its passphrase.")}</p>
${if (error) "<div class=\"e\">" + bi("لم يصل ملف", "No file received") + "</div>" else ""}
<form method="post" action="/restore?c=${esc(code)}" enctype="multipart/form-data"><input type="file" name="f" required><button>${bi("إرسال إلى التلفاز", "Send to TV")}</button></form>""")
}
