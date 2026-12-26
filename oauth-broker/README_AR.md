# خادم OAuth Broker الخاص بـ LAMMA AI (Cloudflare Workers)

> **تنبيه مهم:** هذا المجلد مجهّز محلياً **فقط** كقالب جاهز. لم يتم نشره على الإنترنت، ولم تُفعَّل أي خدمة مدفوعة أو بطاقة دفع، ولا يحتوي على أي مفاتيح أو أسرار.

## الغرض
يُستخدم هذا الخادم المجاني (ضمن الحدود المجانية لـ Cloudflare Workers) لإدارة ربط **Facebook** و**Instagram** و**TikTok** عبر OAuth 2.0 الرسمي بحيث لا تدخل أي أسرار (`app_secret` / `client_secret`) داخل ملف APK.

> أما **YouTube** فيعمل مباشرة من تطبيق Android عبر Google `AuthorizationClient` بدون الحاجة لهذا الخادم أو لأي `client_secret`.

## خصائص الأمان المدمجة
- التحقق من **توقيع Firebase ID Token (RS256)** عبر مفاتيح Google الرسمية.
- التحقق من صلاحية المالك عبر قراءة مستند `/admins/{uid}` من قاعدة بيانات LAMMA AI المخصصة فقط.
- تشفير رموز الوصول داخل KV بخوارزمية **AES-256-GCM** مع IV عشوائي مختلف لكل سجل.
- حماية CSRF عبر `state` عشوائي صالح لمرة واحدة (TTL: 10 دقائق).
- دعم **PKCE (S256)** لمنصة TikTok.
- رفض أي طلب نشر ما لم يتضمن `ownerApproved: true`.
- إجبار TikTok على خصوصية `SELF_ONLY` ما لم يتم تفعيل `TIKTOK_AUDITED=true` بعد التدقيق الرسمي.

## خطوات التفعيل المستقبلية (بعد موافقتك الصريحة فقط)
1. إنشاء حساب Cloudflare مجاني (لا يتطلب خطة مدفوعة للباقة المجانية).
2. إنشاء تطبيقات المطورين الرسمية:
   - **Meta Developers**: إضافة Facebook Login + Instagram Graph API ووضع Redirect URI:
     - `https://<your-worker>/auth/facebook/callback`
     - `https://<your-worker>/auth/instagram/callback`
   - **TikTok Developers**: إضافة Login Kit + Content Posting API ووضع Redirect URI:
     - `https://<your-worker>/auth/tiktok/callback`
3. إنشاء KV Namespace مجاني ووضع معرّفه داخل `wrangler.toml`.
4. رفع الأسرار عبر `wrangler secret put`:
   - `WORKER_PUBLIC_BASE_URL`
   - `TOKEN_ENCRYPTION_KEY_BASE64` (32 بايت عشوائية بصيغة Base64)
   - `META_APP_ID`, `META_APP_SECRET`
   - `TIKTOK_CLIENT_KEY`, `TIKTOK_CLIENT_SECRET`
5. بعد موافقتك على النشر: `npm run deploy:manual-only`.
6. لصق رابط `https://...workers.dev` داخل شاشة **إدارة الحسابات الاجتماعية** في تطبيق LAMMA AI.
