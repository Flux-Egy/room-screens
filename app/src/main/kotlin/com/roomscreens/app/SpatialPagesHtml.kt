package com.roomscreens.app

/**
 * Dark-glass spatial HTML starter surfaces hosted inside 3D WebView panels.
 * Uses pure inline SVG vector icons (zero emoji glyphs), strict RTL Modern Standard Arabic,
 * and explicit viewport widths (700px for 760px cards, 1020px for 1080px widescreen cinema)
 * paired with WebView loadWithOverviewMode + useWideViewPort + setInitialScale(0) so every
 * element fits cleanly with sharp, readable typography on 520dpi displays.
 */
object SpatialPagesHtml {

    private fun headWithViewport(viewportWidthPx: Int): String = """
        <meta charset="utf-8" />
        <meta name="viewport" content="width=$viewportWidthPx" />
        <style>
          * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
          html, body {
            margin: 0;
            padding: 0;
            width: 100%;
            height: 100%;
            background: #141720;
            color: #F4F7FC;
            font-family: -apple-system, "Segoe UI", Roboto, "Noto Sans Arabic", sans-serif;
            overflow: hidden;
          }
          body {
            background:
              radial-gradient(circle at 12% 10%, rgba(56, 139, 253, 0.22), transparent 46%),
              radial-gradient(circle at 88% 92%, rgba(0, 188, 212, 0.16), transparent 48%),
              linear-gradient(160deg, #161A26 0%, #11141D 100%);
            padding: 24px;
            display: flex;
            flex-direction: column;
            gap: 16px;
          }
          a { text-decoration: none; color: inherit; }
          .glass-bar {
            display: flex;
            align-items: center;
            justify-content: space-between;
            background: rgba(255, 255, 255, 0.065);
            border: 1.5px solid rgba(255, 255, 255, 0.14);
            border-radius: 999px;
            padding: 12px 20px;
          }
          .title-row {
            display: flex;
            align-items: center;
            gap: 12px;
            font-size: 22px;
            font-weight: 700;
            color: #FFFFFF;
          }
          .status-chip {
            font-size: 16px;
            font-weight: 700;
            padding: 5px 14px;
            border-radius: 999px;
            background: rgba(79, 195, 247, 0.16);
            border: 1.5px solid rgba(79, 195, 247, 0.36);
            color: #9EE2FF;
          }
          .search-form {
            display: flex;
            align-items: center;
            gap: 10px;
            background: rgba(255, 255, 255, 0.085);
            border: 1.5px solid rgba(255, 255, 255, 0.18);
            border-radius: 20px;
            padding: 8px 14px 8px 8px;
          }
          .search-form input {
            flex: 1;
            min-width: 0;
            border: none;
            outline: none;
            background: transparent;
            color: #FFFFFF;
            font-size: 20px;
            padding: 8px 6px;
          }
          .search-form input::placeholder {
            color: #9BA9BE;
          }
          .search-btn {
            border: none;
            outline: none;
            background: linear-gradient(135deg, #29B6F6 0%, #1565C0 100%);
            color: #FFFFFF;
            border-radius: 14px;
            height: 48px;
            padding: 0 22px;
            display: flex;
            align-items: center;
            justify-content: center;
            font-size: 20px;
            font-weight: 700;
            cursor: pointer;
            flex-shrink: 0;
          }
          .section-label {
            font-size: 18px;
            font-weight: 700;
            color: #A2B0C6;
            padding: 0 6px;
          }
          .tile-grid {
            display: grid;
            grid-template-columns: repeat(2, 1fr);
            gap: 14px;
            flex: 1;
          }
          .tile-card {
            display: flex;
            align-items: center;
            gap: 14px;
            background: rgba(255, 255, 255, 0.068);
            border: 1.5px solid rgba(255, 255, 255, 0.13);
            border-radius: 20px;
            padding: 14px 16px;
          }
          .tile-card:active {
            background: rgba(255, 255, 255, 0.15);
          }
          .icon-badge {
            width: 56px;
            height: 56px;
            border-radius: 16px;
            display: flex;
            align-items: center;
            justify-content: center;
            flex-shrink: 0;
            border: 1.5px solid rgba(255, 255, 255, 0.24);
          }
          .tile-text {
            display: flex;
            flex-direction: column;
            gap: 4px;
            min-width: 0;
          }
          .tile-title {
            font-size: 22px;
            font-weight: 700;
            color: #FFFFFF;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
          }
          .tile-sub {
            font-size: 16px;
            color: #9FAEC4;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
          }
          .footer-hint {
            text-align: center;
            font-size: 16px;
            color: #A0AEC4;
            background: rgba(255, 255, 255, 0.05);
            border: 1px solid rgba(255, 255, 255, 0.10);
            border-radius: 14px;
            padding: 10px 14px;
          }
        </style>
    """.trimIndent()

    fun browserHomeHtml(): String = """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>${headWithViewport(700)}</head>
        <body>
          <div class="glass-bar">
            <div class="title-row">
              <svg width="26" height="26" viewBox="0 0 24 24" fill="none">
                <circle cx="12" cy="12" r="9" stroke="#64B5F6" stroke-width="2"/>
                <path d="M3.5 12h17M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18" stroke="#64B5F6" stroke-width="1.8"/>
              </svg>
              <span>متصفح الويب</span>
            </div>
            <span class="status-chip">متصفح مكاني</span>
          </div>

          <form class="search-form" action="https://duckduckgo.com/" method="get">
            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" style="flex-shrink:0;opacity:0.8;">
              <circle cx="11" cy="11" r="7" stroke="#CBD5E1" stroke-width="2"/>
              <path d="M16.5 16.5L21 21" stroke="#CBD5E1" stroke-width="2" stroke-linecap="round"/>
            </svg>
            <input type="search" name="q" placeholder="ابحث في الويب..." autocomplete="off" />
            <button class="search-btn" type="submit">بحث</button>
          </form>

          <div class="section-label">اختصارات سريعة</div>

          <div class="tile-grid">
            <a class="tile-card" href="https://m.youtube.com">
              <div class="icon-badge" style="background:linear-gradient(135deg,#EF5350,#B71C1C);">
                <svg width="28" height="28" viewBox="0 0 24 24" fill="#FFFFFF">
                  <path d="M8 6.5v11l9.5-5.5L8 6.5z"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">يوتيوب</span>
                <span class="tile-sub">مشاهدة مباشرة</span>
              </div>
            </a>

            <a class="tile-card" href="https://ar.wikipedia.org">
              <div class="icon-badge" style="background:linear-gradient(135deg,#26A69A,#00695C);">
                <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <path d="M4 5.5A2.5 2.5 0 0 1 6.5 3H20v17H6.5A2.5 2.5 0 0 0 4 22V5.5z"/>
                  <path d="M8 7h8M8 11h6"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">ويكيبيديا</span>
                <span class="tile-sub">الموسوعة العربية</span>
              </div>
            </a>

            <a class="tile-card" href="https://duckduckgo.com">
              <div class="icon-badge" style="background:linear-gradient(135deg,#42A5F5,#1565C0);">
                <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.2">
                  <circle cx="11" cy="11" r="6.5"/>
                  <path d="M16 16l4.5 4.5" stroke-linecap="round"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">بحث سريع</span>
                <span class="tile-sub">تصفح خاص</span>
              </div>
            </a>

            <a class="tile-card" href="https://news.google.com/?hl=ar">
              <div class="icon-badge" style="background:linear-gradient(135deg,#5C6BC0,#283593);">
                <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <rect x="3" y="4" width="18" height="16" rx="2"/>
                  <path d="M7 8h10M7 12h6M7 16h8"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">أخبار</span>
                <span class="tile-sub">آخر العناوين</span>
              </div>
            </a>

            <a class="tile-card" href="https://www.crazygames.com">
              <div class="icon-badge" style="background:linear-gradient(135deg,#AB47BC,#6A1B9A);">
                <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <rect x="3" y="7" width="18" height="10" rx="5"/>
                  <path d="M8 10v4M6 12h4"/>
                  <circle cx="15.5" cy="11" r="1" fill="#FFFFFF"/>
                  <circle cx="17.5" cy="13" r="1" fill="#FFFFFF"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">ألعاب ويب</span>
                <span class="tile-sub">لعب فوري</span>
              </div>
            </a>

            <a class="tile-card" href="https://www.openstreetmap.org">
              <div class="icon-badge" style="background:linear-gradient(135deg,#66BB6A,#2E7D32);">
                <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <path d="M12 21s6-5.2 6-10.5a6 6 0 1 0-12 0C6 15.8 12 21 12 21z"/>
                  <circle cx="12" cy="10.5" r="2"/>
                </svg>
              </div>
              <div class="tile-text">
                <span class="tile-title">خرائط</span>
                <span class="tile-sub">استكشاف العالم</span>
              </div>
            </a>
          </div>

          <div class="footer-hint">اسحب الشريط السفلي للتحريك أو اقرص بإصبعين للتكبير</div>
        </body>
        </html>
    """.trimIndent()

    fun videoHubHtml(): String = """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>
          ${headWithViewport(700)}
          <style>
            .hero-card {
              display: flex;
              flex-direction: column;
              justify-content: space-between;
              padding: 24px;
              border-radius: 24px;
              background: linear-gradient(135deg, rgba(229, 57, 53, 0.36), rgba(28, 32, 46, 0.94));
              border: 1.5px solid rgba(255, 138, 128, 0.36);
              flex: 1.3;
              gap: 16px;
            }
            .hero-top {
              display: flex;
              align-items: center;
              gap: 18px;
            }
            .play-circle {
              width: 68px;
              height: 68px;
              border-radius: 50%;
              background: linear-gradient(135deg, #FF5252, #C62828);
              display: flex;
              align-items: center;
              justify-content: center;
              flex-shrink: 0;
              box-shadow: 0 8px 22px rgba(198, 40, 40, 0.45);
            }
            .hero-cta {
              align-self: flex-start;
              background: rgba(255, 255, 255, 0.18);
              border: 1.5px solid rgba(255, 255, 255, 0.32);
              color: #FFFFFF;
              border-radius: 999px;
              padding: 10px 22px;
              font-size: 18px;
              font-weight: 700;
            }
            .action-pair {
              display: grid;
              grid-template-columns: 1fr 1fr;
              gap: 14px;
              flex: 0.95;
            }
            .action-card {
              display: flex;
              flex-direction: column;
              justify-content: center;
              gap: 10px;
              padding: 18px;
              border-radius: 20px;
              background: rgba(255, 255, 255, 0.068);
              border: 1.5px solid rgba(255, 255, 255, 0.13);
            }
            .media-strip {
              display: flex;
              align-items: center;
              justify-content: space-around;
              background: rgba(255, 255, 255, 0.075);
              border: 1.5px solid rgba(255, 255, 255, 0.16);
              border-radius: 999px;
              padding: 12px 18px;
            }
            .ctrl-btn {
              width: 56px;
              height: 56px;
              border-radius: 50%;
              display: flex;
              align-items: center;
              justify-content: center;
              background: rgba(255, 255, 255, 0.10);
            }
            .ctrl-btn.primary {
              width: 64px;
              height: 64px;
              background: #FFFFFF;
            }
          </style>
        </head>
        <body>
          <div class="glass-bar">
            <div class="title-row">
              <svg width="26" height="26" viewBox="0 0 24 24" fill="#FF6E6E">
                <rect x="2" y="5" width="20" height="14" rx="4"/>
                <path d="M10 9l6 3-6 3V9z" fill="#141720"/>
              </svg>
              <span>مقاطع الفيديو</span>
            </div>
            <span class="status-chip" style="background:rgba(255,82,82,0.18);border-color:rgba(255,138,128,0.40);color:#FFCDD2;">وسائط حية</span>
          </div>

          <a class="hero-card" href="https://m.youtube.com">
            <div class="hero-top">
              <div class="play-circle">
                <svg width="34" height="34" viewBox="0 0 24 24" fill="#FFFFFF">
                  <path d="M8.5 6.5v11l9.5-5.5-9.5-5.5z"/>
                </svg>
              </div>
              <div>
                <div style="font-size:25px;font-weight:700;color:#FFFFFF;margin-bottom:6px;">يوتيوب للمتصفح</div>
                <div style="font-size:18px;color:#DCE4F2;line-height:1.45;">شاهد المقاطع مباشرة داخل النافذة ثلاثية الأبعاد</div>
              </div>
            </div>
            <span class="hero-cta">فتح يوتيوب الآن</span>
          </a>

          <div class="action-pair">
            <a class="action-card" href="https://roomscreens.local/action/gallery">
              <div class="icon-badge" style="background:linear-gradient(135deg,#AB47BC,#5E35B1);width:52px;height:52px;">
                <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <rect x="3" y="4" width="18" height="16" rx="2.5"/>
                  <path d="M3 16l5-5 4 4 3-3 6 5"/>
                  <circle cx="9" cy="9" r="1.5" fill="#FFFFFF"/>
                </svg>
              </div>
              <div class="tile-title">معرض الجهاز</div>
              <div class="tile-sub">تشغيل فيديو محلي</div>
            </a>

            <a class="action-card" href="https://roomscreens.local/action/cinema">
              <div class="icon-badge" style="background:linear-gradient(135deg,#26C6DA,#00838F);width:52px;height:52px;">
                <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                  <path d="M3 7c5-2 13-2 18 0v10c-5-2-13-2-18 0V7z"/>
                </svg>
              </div>
              <div class="tile-title">سينما ٧٦°</div>
              <div class="tile-sub">توسيع منحنٍ فوري</div>
            </a>
          </div>

          <div class="media-strip">
            <a class="ctrl-btn" href="https://roomscreens.local/action/media_prev" aria-label="ترجيع">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="#FFFFFF">
                <path d="M11 18V6l-8.5 6 8.5 6zm.5-6l8.5 6V6l-8.5 6z"/>
              </svg>
            </a>
            <a class="ctrl-btn primary" href="https://roomscreens.local/action/media_play" aria-label="تشغيل وإيقاف">
              <svg width="30" height="30" viewBox="0 0 24 24" fill="#141720">
                <path d="M8 5v14l11-7z"/>
              </svg>
            </a>
            <a class="ctrl-btn" href="https://roomscreens.local/action/media_next" aria-label="تقديم">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="#FFFFFF">
                <path d="M4 18l8.5-6L4 6v12zm9-12v12l8.5-6L13 6z"/>
              </svg>
            </a>
            <a class="ctrl-btn" href="https://roomscreens.local/action/media_mute" aria-label="الصوت">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                <path d="M11 5L6 9H3v6h3l5 4V5z" fill="#FFFFFF"/>
                <path d="M15.5 8.5a5 5 0 0 1 0 7M18.5 6a8.5 8.5 0 0 1 0 12" stroke-linecap="round"/>
              </svg>
            </a>
          </div>
        </body>
        </html>
    """.trimIndent()

    fun curvedCinemaHtml(): String = """
        <!doctype html>
        <html dir="rtl" lang="ar">
        <head>
          ${headWithViewport(1020)}
          <style>
            body { padding: 26px 32px; gap: 20px; }
            .cinema-hero {
              flex: 1;
              border-radius: 26px;
              background: linear-gradient(135deg, rgba(21, 101, 192, 0.30), rgba(0, 137, 123, 0.24));
              border: 1.5px solid rgba(255, 255, 255, 0.18);
              padding: 28px 32px;
              display: flex;
              flex-direction: column;
              justify-content: space-between;
              gap: 20px;
            }
            .cinema-grid {
              display: grid;
              grid-template-columns: repeat(3, 1fr);
              gap: 18px;
            }
          </style>
        </head>
        <body>
          <div class="glass-bar">
            <div class="title-row">
              <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#4FC3F7" stroke-width="2">
                <path d="M2.5 6.5c5.5-2.2 13.5-2.2 19 0v11c-5.5-2.2-13.5-2.2-19 0v-11z"/>
              </svg>
              <span>شاشة السينما المنحنية</span>
            </div>
            <span class="status-chip">انحناء تلقائي ٧٦°</span>
          </div>

          <div class="cinema-hero">
            <div>
              <div style="font-size:32px;font-weight:700;margin-bottom:10px;">عرض سينمائي واسع محيط بك</div>
              <div style="font-size:20px;color:#D6E0F0;line-height:1.5;">تلتف الشاشة بانسيابية عند تجاوز عرض ٦٠° لتجربة مشاهدة غامرة داخل غرفتك أو أي بيئة افتراضية.</div>
            </div>

            <div class="cinema-grid">
              <a class="tile-card" href="https://m.youtube.com">
                <div class="icon-badge" style="background:linear-gradient(135deg,#EF5350,#B71C1C);">
                  <svg width="28" height="28" viewBox="0 0 24 24" fill="#FFFFFF"><path d="M8 6.5v11l9.5-5.5L8 6.5z"/></svg>
                </div>
                <div class="tile-text">
                  <span class="tile-title">يوتيوب</span>
                  <span class="tile-sub">مشاهدة عريضة</span>
                </div>
              </a>

              <a class="tile-card" href="https://roomscreens.local/action/gallery">
                <div class="icon-badge" style="background:linear-gradient(135deg,#AB47BC,#5E35B1);">
                  <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                    <rect x="3" y="4" width="18" height="16" rx="2.5"/>
                    <path d="M3 16l5-5 4 4 3-3 6 5"/>
                  </svg>
                </div>
                <div class="tile-text">
                  <span class="tile-title">فيديو محلي</span>
                  <span class="tile-sub">من المعرض</span>
                </div>
              </a>

              <a class="tile-card" href="https://duckduckgo.com">
                <div class="icon-badge" style="background:linear-gradient(135deg,#42A5F5,#1565C0);">
                  <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2">
                    <circle cx="11" cy="11" r="6.5"/><path d="M16 16l4.5 4.5" stroke-linecap="round"/>
                  </svg>
                </div>
                <div class="tile-text">
                  <span class="tile-title">بحث الويب</span>
                  <span class="tile-sub">تصفح عريض</span>
                </div>
              </a>
            </div>
          </div>
        </body>
        </html>
    """.trimIndent()
}
