# Proje bağlamı (yeni bir sohbette devam etmek için)

Bu dosya, çalışmaya yeni bir sohbetten devam eden birinin (veya Claude'un) hızlıca ayağa kalkması için yazıldı.
Kullanıcı Türkçe konuşuyor; cevaplar Türkçe olmalı.

## Proje
`canbcyc/URLCheck`, [TrianguloY/URLCheck](https://github.com/TrianguloY/URLCheck) (CC BY 4.0) uygulamasının çatalı.
Atıf uygulamanın Hakkında ekranında duruyor (kaynak, lisans linki, değişiklik belirtimi). Paket adında `trianguloy` yok:
`applicationId com.canbcyc.urlcheck` (alpha: `com.canbcyc.urlcheck.alpha`). Java paketi (`com.trianguloy.urlchecker`) değişmedi.

Android, Java, minSdk 19, framework Activity (AppCompat yok). **Material 3 / Material You yok** (klasik `android:Theme.Material*`).

## Kullanıcının kalıcı istekleri
- Düzenleme **popup/diyalog ile değil, satır içinde (inline)** olmalı.
- Ayarlarda **çerçeve/kenarlık yok**. Metin kutuları arka plana yakın dolgu, kenarlıksız, yuvarlak.
- Metinlerde **alt çizgi yok** (linkler dahil).
- Üç tema: koyu / açık / sepya; her renk slotu düzenlenebilir (hex, #AARRGGBB), ayrı uygulama ve link penceresi grupları, vurgu (highlight) rengi + opaklık, font içe aktarma.
- Her şey ana ekranda ikonlu kutular olarak görünsün (modüller, tema, codec, instance, şablonlar, makrolar, yedekle...).
- Release: sadece elle tetiklenen **Manual release** workflow'u; APK'yı doğrudan release'e koyar, artifact **biriktirmez**.
- Kullanıcı PR'ları **kendisi merge eder**; master'a doğrudan push yok. Çalışma dalı `diagnose`.
- Uygulama imzalanmadı (alpha = debug imzalı; güncellemek için eskisini kaldırmak gerekebilir).

## Özellikler (nerede?)
Kod: `app/src/main/java/com/trianguloy/urlchecker/`
- **Codec** `modules/list/CodecModule.java`, mantık `modules/companions/UrlCodec.java` (saf Java).
  Encode: seçili parçalar silinir (`https://`, `www.`, `.com`), `/`→`%2F`, `%`→`%25`;
  dosya uzantısı noktası silinir (`file.html`→`filehtml`; uzantılar ayarlanabilir: html,php,aspx);
  listede olup **işaretli olmayan** alan adı uzantılarının (`.net`, `.org`...) yalnızca noktası silinir (`example.net`→`examplenet`).
  Decode bunların hepsini geri koyar, `https://` ekler, eski `(dot)` formatını da çözer.
- **Instance yönlendirme** `modules/list/InstancesModule.java`, `companions/InstanceFormat.java`, `InstanceStore.java`.
  Sınırsız site/instance, metin (`[x.com]`, `@x.com`, `# https://x.com` başlıkları, `---`) veya JSON içe aktarma.
  Satır biçimleri: `nitter.net` (domain swap), `+https://web.archive.org/web/` (append: orijinal link sonuna eklenir),
  `https://r.jina.ai/{url}` (şablon; `{url} {url:enc} {host} {path}`).
  Tuş yalnızca linkin sitesi listede varsa görünür. Instance üzerindeyken ◀ ▶ ile diğerlerine geçilir.
  Son 10 yönlendirme (`inst_history`) orijinal linkle saklanır; ayarlardan kopyalanıp açılabilir.
- **Link şablonları** `modules/list/TemplatesModule.java`, `companions/TemplateUtil.java`. `{ad}` / `{ad:enc}`.
  Ana kutuya yazılan metin değişkeni doldurur (`{url}`/`{link}` tüm metni, ilk diğer değişken link olmayan metni alır).
  Ayarda: satırı sağa kaydır = düzenle, basılı tut + sürükle = sırala.
- **Makrolar** `modules/list/MacrosModule.java`, `companions/MacroEngine.java`. Adımlar: replace, regex, remove-param,
  set-param, extract-param, strip-query, strip-fragment, scheme, host, add/remove-prefix/suffix, decode, encode, instance.
  Kayıt: ● Kaydet → linkleri sırayla tutar → ■ Bitir; her geçiş çalıştırılarak doğrulanır, ağ yönlendirmeleri makroya girmez.
- **Tema** `utilities/ThemeColors.java`, `ThemeApplier.java`, `activities/ThemeActivity.java`.
  Pencere arka planı **değiştirilmez, renk filtresiyle boyanır** (insets kaybolmasın). Renk önizlemeleri `tag_skip_theme` etiketli.
- **Yedekleme** `activities/BackupActivity.java` (orijinaldeki): tercihler + dosyalar (instance listeleri, font). Ana ekranda kutu var.
- **Pano gerekmez**: `ShortcutsActivity` panoda link yoksa boş link penceresi açar.
- Çökme ekranı: `utilities/CrashReporter.java`, `activities/CrashActivity.java` (ayrı `:crash` süreci).

## Tuzaklar (acıyla öğrenildi)
- Regex'te **kapanış `}` kaçırılmalı** (`\\}`): Android ICU motoru kaçışsız `}`'i reddeder, masaüstü JVM kabul eder.
- `java.util.function.*` ve `Map.computeIfAbsent` kullanma; projenin `JavaUtils.Function`'ı var.
- `@color/app`, `?android:attr/colorAccent`'a eşit; **colorAccent'i `@color/app`'e bağlama** (kaynak döngüsü → açılışta çökme). Stil `@color/accent_fixed` kullanır.
- String kaynaklarında `%` veya `{}` varsa `formatted="false"`; kesme `\'`.
- Yeni özellikte hem `values/strings.xml` hem `values-tr/strings.xml` güncellenir.

## Çalışma düzeni
1. `git checkout -B diagnose <master>` → değişiklik → commit → `git push -f origin diagnose`.
2. `diagnose` dalına push, **Diagnose** workflow'unu çalıştırır (emülatör API 34): `.github/diagnose.sh` her ekranı açar, instance/şablon/pano senaryolarını dener, `FATAL EXCEPTION` arar. Loglar: `gh api repos/canbcyc/urlcheck/actions/jobs/<id>/logs`.
3. PR aç (`gh api repos/canbcyc/urlcheck/pulls`), kullanıcı merge eder, sonra Actions → **Manual release**.
4. Saf Java sınıfları (UrlCodec, InstanceFormat, MacroEngine, TemplateUtil) `javac` ile masaüstünde test edilebilir; ama Android'e özgü farklar (ICU regex) için emülatör şart.
- Stop hook'unun "unpushed commits" uyarısı sığ klon yüzünden yanlış alarm olabilir: `git ls-remote --heads origin diagnose` ile yerel HEAD'i karşılaştır.

## Açık fikirler
- Başka uygulamayı açan çağrıları onaya bağlayan ayrı bir erişilebilirlik servisi uygulaması (ayrı depo, ayrı sohbet): geçişi engellemez, açıldıktan sonra geri alır.
- `market://` linklerini yakalayıp Play linkini gösteren modül.
