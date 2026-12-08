package com.mehmet.dosyapaylasim.server

object WebAssets {

    fun loginHtml(errorMessage: String? = null): String {
        val escapedErr = errorMessage
            ?.replace("&", "&amp;")
            ?.replace("<", "&lt;")
            ?.replace(">", "&gt;")
            ?: ""
        val errDisplay = if (escapedErr.isNotEmpty()) "block" else "none"

        return """<!DOCTYPE html>
<html lang="tr">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Dosya Paylaşım — PIN Girişi</title>
<style>
  :root {
    --bg: #0b1220;
    --card: #111c30;
    --border: #1e2f4d;
    --text: #f1f5f9;
    --muted: #94a3b8;
    --accent: #14b8a6;
    --accent-hover: #0d9488;
    --danger: #f87171;
    --danger-bg: rgba(248, 113, 113, 0.12);
  }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: radial-gradient(circle at top, #13233d 0%, var(--bg) 65%);
    color: var(--text);
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 20px;
  }
  .card {
    width: 100%;
    max-width: 400px;
    background: var(--card);
    border: 1px solid var(--border);
    border-radius: 20px;
    padding: 32px 26px;
    box-shadow: 0 24px 60px rgba(0, 0, 0, 0.45);
    text-align: center;
  }
  .badge {
    width: 60px;
    height: 60px;
    margin: 0 auto 18px;
    border-radius: 16px;
    background: rgba(20, 184, 166, 0.14);
    border: 1px solid rgba(20, 184, 166, 0.35);
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 28px;
  }
  h1 { font-size: 22px; font-weight: 700; margin-bottom: 8px; }
  p.sub { color: var(--muted); font-size: 14px; line-height: 1.5; margin-bottom: 24px; }
  .err {
    display: $errDisplay;
    background: var(--danger-bg);
    border: 1px solid rgba(248, 113, 113, 0.35);
    color: var(--danger);
    border-radius: 12px;
    padding: 11px 14px;
    font-size: 13px;
    margin-bottom: 18px;
    text-align: left;
  }
  input[type="text"] {
    width: 100%;
    background: #0a1425;
    border: 1.5px solid var(--border);
    border-radius: 14px;
    color: var(--text);
    font-size: 28px;
    font-weight: 700;
    letter-spacing: 8px;
    text-align: center;
    padding: 16px 14px;
    outline: none;
    transition: border-color .2s, box-shadow .2s;
  }
  input[type="text"]:focus {
    border-color: var(--accent);
    box-shadow: 0 0 0 3px rgba(20, 184, 166, 0.2);
  }
  button {
    width: 100%;
    margin-top: 16px;
    padding: 14px 18px;
    border: none;
    border-radius: 14px;
    background: var(--accent);
    color: #042f2e;
    font-size: 16px;
    font-weight: 700;
    cursor: pointer;
    transition: background .15s, transform .1s;
  }
  button:hover { background: var(--accent-hover); color: #fff; }
  button:active { transform: scale(0.99); }
  button:disabled { opacity: 0.6; cursor: not-allowed; }
  .hint {
    margin-top: 18px;
    font-size: 12px;
    color: var(--muted);
    line-height: 1.5;
  }
</style>
</head>
<body>
  <div class="card">
    <div class="badge">&#128274;</div>
    <h1>Dosya Paylaşım</h1>
    <p class="sub">Telefon ekranında görünen 6 haneli tek seferlik PIN kodunu girin.</p>
    <div id="errBox" class="err">$escapedErr</div>
    <form id="pinForm">
      <input id="pinInput" type="text" inputmode="numeric" autocomplete="one-time-code"
             maxlength="7" placeholder="000 000" autofocus required />
      <button id="submitBtn" type="submit">Bağlan</button>
    </form>
    <p class="hint">Güvenlik gereği her PIN yalnızca bir kez kullanılır. Giriş yaptıktan sonra telefon yeni bir PIN üretir.</p>
  </div>
<script>
(function() {
  var form = document.getElementById('pinForm');
  var input = document.getElementById('pinInput');
  var errBox = document.getElementById('errBox');
  var btn = document.getElementById('submitBtn');

  input.addEventListener('input', function() {
    var digits = input.value.replace(/\D/g, '').slice(0, 6);
    input.value = digits.length > 3 ? digits.slice(0, 3) + ' ' + digits.slice(3) : digits;
  });

  form.addEventListener('submit', function(e) {
    e.preventDefault();
    var pin = input.value.replace(/\D/g, '');
    if (pin.length < 4) {
      showError('Lütfen 6 haneli PIN kodunu girin.');
      return;
    }
    btn.disabled = true;
    btn.textContent = 'Kontrol ediliyor...';
    errBox.style.display = 'none';

    fetch('/api/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pin: pin })
    })
    .then(function(res) { return res.json().then(function(data) { return { ok: res.ok, data: data }; }); })
    .then(function(result) {
      if (result.ok && result.data.ok) {
        window.location.href = '/';
      } else {
        showError((result.data && result.data.error) || 'PIN kodu hatalı.');
        input.select();
        btn.disabled = false;
        btn.textContent = 'Bağlan';
      }
    })
    .catch(function() {
      showError('Sunucuya bağlanılamadı. Telefonun aynı Wi-Fi ağında olduğundan emin olun.');
      btn.disabled = false;
      btn.textContent = 'Bağlan';
    });
  });

  function showError(msg) {
    errBox.textContent = msg;
    errBox.style.display = 'block';
  }
})();
</script>
</body>
</html>"""
    }

    fun mainHtml(pinEnabled: Boolean): String {
        val logoutBtnHtml = if (pinEnabled) {
            """<button class="btn btn-ghost" id="logoutBtn" title="Oturumu kapat">Çıkış</button>"""
        } else {
            ""
        }

        return """<!DOCTYPE html>
<html lang="tr">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Dosya Paylaşım</title>
<style>
  :root {
    --bg: #0b1220;
    --surface: #111c30;
    --surface-2: #16233b;
    --border: #1e2f4d;
    --text: #f1f5f9;
    --muted: #94a3b8;
    --accent: #14b8a6;
    --accent-hover: #0d9488;
    --accent-soft: rgba(20, 184, 166, 0.16);
    --danger: #f87171;
    --danger-soft: rgba(248, 113, 113, 0.14);
    --success: #34d399;
  }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: var(--bg);
    color: var(--text);
    min-height: 100vh;
    padding-bottom: 84px;
  }
  header {
    position: sticky;
    top: 0;
    z-index: 20;
    background: rgba(11, 18, 32, 0.92);
    backdrop-filter: blur(10px);
    border-bottom: 1px solid var(--border);
  }
  .header-inner {
    max-width: 1120px;
    margin: 0 auto;
    padding: 12px 18px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
  }
  .brand { display: flex; align-items: center; gap: 10px; }
  .brand-icon {
    width: 38px; height: 38px; border-radius: 11px;
    background: var(--accent-soft);
    border: 1px solid rgba(20, 184, 166, 0.35);
    display: flex; align-items: center; justify-content: center;
    font-size: 19px;
  }
  .brand h1 { font-size: 17px; font-weight: 700; }
  .brand small { display: block; font-size: 12px; color: var(--muted); }
  .header-actions { display: flex; gap: 8px; flex-wrap: wrap; }

  .btn {
    border: 1px solid var(--border);
    background: var(--surface-2);
    color: var(--text);
    padding: 8px 13px;
    border-radius: 10px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    text-decoration: none;
    display: inline-flex;
    align-items: center;
    gap: 6px;
    transition: background .15s, border-color .15s;
  }
  .btn:hover { background: #1d2f4f; border-color: #2e4770; }
  .btn-primary { background: var(--accent); border-color: var(--accent); color: #042f2e; }
  .btn-primary:hover { background: var(--accent-hover); border-color: var(--accent-hover); color: #fff; }
  .btn-ghost { background: transparent; }
  .btn-danger { color: var(--danger); border-color: rgba(248, 113, 113, 0.35); background: var(--danger-soft); }
  .btn-danger:hover { background: rgba(248, 113, 113, 0.25); }
  .btn-sm { padding: 5px 9px; font-size: 12px; border-radius: 8px; }
  .btn.active { background: var(--accent-soft); border-color: var(--accent); color: var(--accent); }

  main {
    max-width: 1120px;
    margin: 18px auto 0;
    padding: 0 18px;
    display: flex;
    flex-direction: column;
    gap: 14px;
  }

  .dropzone {
    background: var(--surface);
    border: 2px dashed #2b446d;
    border-radius: 16px;
    padding: 18px 16px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 14px;
    flex-wrap: wrap;
    transition: border-color .2s, background .2s;
  }
  .dropzone.drag-over {
    border-color: var(--accent);
    background: rgba(20, 184, 166, 0.12);
  }
  .dropzone-text { display: flex; align-items: center; gap: 12px; flex: 1; min-width: 220px; }
  .dropzone-icon { font-size: 26px; }
  .dropzone h2 { font-size: 15px; margin-bottom: 3px; }
  .dropzone p { font-size: 12px; color: var(--muted); line-height: 1.4; }
  #fileInput { display: none; }

  .queue {
    display: none;
    flex-direction: column;
    gap: 8px;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 14px;
    padding: 12px 14px;
  }
  .queue.visible { display: flex; }
  .queue-title { display: flex; justify-content: space-between; align-items: center; font-size: 13px; font-weight: 600; color: var(--muted); }
  .upload-row { background: var(--surface-2); border: 1px solid var(--border); border-radius: 10px; padding: 9px 11px; }
  .upload-meta { display: flex; justify-content: space-between; gap: 8px; font-size: 13px; margin-bottom: 5px; }
  .upload-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-weight: 600; }
  .upload-status { color: var(--muted); white-space: nowrap; font-size: 12px; }
  .upload-status.done { color: var(--success); }
  .upload-status.err { color: var(--danger); }
  .bar-bg { height: 6px; background: #0b1424; border-radius: 999px; overflow: hidden; }
  .bar-fill { height: 100%; width: 0%; background: var(--accent); transition: width .12s linear; }

  .controls-card {
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 14px;
    padding: 12px 14px;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }
  .toolbar-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    flex-wrap: wrap;
  }
  .crumbs { display: flex; align-items: center; flex-wrap: wrap; gap: 4px; font-size: 14px; }
  .crumb { color: var(--accent); cursor: pointer; padding: 4px 7px; border-radius: 7px; }
  .crumb:hover { background: var(--accent-soft); }
  .crumb.current { color: var(--text); font-weight: 700; cursor: default; }
  .crumb.current:hover { background: transparent; }
  .crumb-sep { color: var(--muted); }

  .search-input, .select-input {
    background: #0a1425;
    border: 1px solid var(--border);
    border-radius: 9px;
    color: var(--text);
    padding: 7px 11px;
    font-size: 13px;
    outline: none;
  }
  .search-input:focus, .select-input:focus { border-color: var(--accent); }
  .search-input { min-width: 180px; flex: 1; max-width: 260px; }

  .chips { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
  .chip {
    border: 1px solid var(--border);
    background: #0d182b;
    color: var(--muted);
    padding: 5px 10px;
    border-radius: 999px;
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
    transition: all .15s;
  }
  .chip:hover { color: var(--text); border-color: #2f4b78; }
  .chip.active { background: var(--accent-soft); border-color: var(--accent); color: var(--accent); }

  .view-group { display: inline-flex; gap: 4px; }
  .sort-group { display: inline-flex; gap: 6px; align-items: center; flex-wrap: wrap; }
  .select-all-label {
    display: inline-flex; align-items: center; gap: 6px;
    font-size: 13px; color: var(--muted); cursor: pointer; user-select: none;
  }
  .select-all-label input, .item-chk {
    width: 17px; height: 17px; accent-color: var(--accent); cursor: pointer;
  }

  /* Bulk action bar */
  .bulk-bar {
    display: none;
    position: fixed;
    left: 50%;
    bottom: 18px;
    transform: translateX(-50%);
    z-index: 40;
    background: #162642;
    border: 1px solid var(--accent);
    box-shadow: 0 16px 40px rgba(0, 0, 0, 0.55);
    border-radius: 14px;
    padding: 10px 16px;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
    max-width: calc(100vw - 24px);
  }
  .bulk-bar.visible { display: flex; }
  .bulk-count { font-size: 13px; font-weight: 700; color: var(--accent); margin-right: 4px; }

  /* Container */
  .list-card {
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 16px;
    overflow: hidden;
  }
  .list-empty { padding: 42px 20px; text-align: center; color: var(--muted); font-size: 14px; }

  /* Detailed List Mode */
  .item-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 10px 14px;
    border-bottom: 1px solid var(--border);
    transition: background .12s;
  }
  .item-row:last-child { border-bottom: none; }
  .item-row:hover { background: rgba(255, 255, 255, 0.025); }
  .item-row.selected { background: rgba(20, 184, 166, 0.09); }
  .item-left { display: flex; align-items: center; gap: 11px; min-width: 0; flex: 1; cursor: pointer; }
  .item-ico {
    width: 42px; height: 42px; border-radius: 10px;
    background: var(--surface-2);
    display: flex; align-items: center; justify-content: center;
    font-size: 20px; flex-shrink: 0; overflow: hidden;
  }
  .item-ico img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .item-info { min-width: 0; }
  .item-name { font-size: 14px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .item-sub { font-size: 12px; color: var(--muted); margin-top: 2px; }
  .item-actions { display: flex; align-items: center; gap: 5px; flex-shrink: 0; flex-wrap: wrap; }

  /* Grid Modes (Small & Large) */
  .grid-wrap {
    display: grid;
    gap: 12px;
    padding: 14px;
  }
  .grid-wrap.small { grid-template-columns: repeat(auto-fill, minmax(138px, 1fr)); }
  .grid-wrap.large { grid-template-columns: repeat(auto-fill, minmax(215px, 1fr)); }

  .tile {
    position: relative;
    background: var(--surface-2);
    border: 1px solid var(--border);
    border-radius: 14px;
    overflow: hidden;
    display: flex;
    flex-direction: column;
    transition: border-color .15s, transform .12s;
  }
  .tile:hover { border-color: #2f4b78; transform: translateY(-1px); }
  .tile.selected { border-color: var(--accent); box-shadow: 0 0 0 2px rgba(20, 184, 166, 0.28); }
  .tile-chk {
    position: absolute;
    top: 8px;
    left: 8px;
    z-index: 3;
    background: rgba(11, 18, 32, 0.72);
    border-radius: 6px;
    padding: 3px;
    display: flex;
  }
  .tile-preview {
    width: 100%;
    background: #0c1629;
    display: flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    position: relative;
    overflow: hidden;
  }
  .grid-wrap.small .tile-preview { height: 96px; font-size: 34px; }
  .grid-wrap.large .tile-preview { height: 170px; font-size: 52px; }
  .tile-preview img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .tile-badge {
    position: absolute;
    bottom: 6px;
    right: 6px;
    background: rgba(11, 18, 32, 0.8);
    color: #fff;
    font-size: 10px;
    font-weight: 700;
    padding: 2px 6px;
    border-radius: 6px;
    text-transform: uppercase;
  }
  .tile-body { padding: 9px 10px; display: flex; flex-direction: column; gap: 4px; flex: 1; }
  .tile-name {
    font-size: 13px; font-weight: 600;
    overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
    cursor: pointer;
  }
  .tile-meta { font-size: 11px; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .tile-actions { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 6px; }
  .tile-actions .btn-sm { padding: 4px 7px; font-size: 11px; }

  /* Move Modal */
  .modal-backdrop {
    display: none;
    position: fixed;
    inset: 0;
    background: rgba(0, 0, 0, 0.65);
    z-index: 60;
    align-items: center;
    justify-content: center;
    padding: 16px;
  }
  .modal-backdrop.open { display: flex; }
  .modal {
    width: 100%;
    max-width: 460px;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 18px;
    padding: 18px;
    display: flex;
    flex-direction: column;
    gap: 12px;
    max-height: 82vh;
  }
  .modal h3 { font-size: 16px; }
  .modal-path { font-size: 12px; color: var(--accent); background: #0a1425; padding: 8px 10px; border-radius: 8px; }
  .modal-dirs {
    overflow-y: auto;
    border: 1px solid var(--border);
    border-radius: 10px;
    max-height: 280px;
    background: #0c1527;
  }
  .modal-dir-item {
    padding: 10px 12px;
    border-bottom: 1px solid var(--border);
    cursor: pointer;
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 13px;
  }
  .modal-dir-item:last-child { border-bottom: none; }
  .modal-dir-item:hover { background: var(--surface-2); }
  .modal-footer { display: flex; justify-content: flex-end; gap: 8px; }

  .toast {
    position: fixed;
    bottom: 20px;
    right: 20px;
    background: #1e293b;
    border: 1px solid #334155;
    color: var(--text);
    padding: 11px 15px;
    border-radius: 12px;
    font-size: 13px;
    box-shadow: 0 12px 30px rgba(0, 0, 0, 0.4);
    opacity: 0;
    transform: translateY(12px);
    transition: opacity .2s, transform .2s;
    pointer-events: none;
    z-index: 80;
  }
  .toast.show { opacity: 1; transform: translateY(0); }

  @media (max-width: 680px) {
    .item-row { flex-direction: column; align-items: stretch; gap: 8px; }
    .item-actions { justify-content: flex-end; }
    .search-input { max-width: none; width: 100%; }
  }
</style>
</head>
<body>
  <header>
    <div class="header-inner">
      <div class="brand">
        <div class="brand-icon">&#128193;</div>
        <div>
          <h1>Dosya Paylaşım</h1>
          <small id="rootLabel">Bağlanıyor...</small>
        </div>
      </div>
      <div class="header-actions">
        <button class="btn" id="newFolderBtn">+ Yeni Klasör</button>
        <button class="btn" id="refreshBtn">&#8635; Yenile</button>
        $logoutBtnHtml
      </div>
    </div>
  </header>

  <main>
    <section class="dropzone" id="dropzone">
      <div class="dropzone-text">
        <div class="dropzone-icon">&#11014;&#65039;</div>
        <div>
          <h2>Telefona Dosya Yükle</h2>
          <p>Dosyaları farenizle sürükleyip bu kutuya bırakabilir veya butondan seçebilirsiniz.</p>
        </div>
      </div>
      <button class="btn btn-primary" id="pickFilesBtn">Dosya Seç ve Yükle</button>
      <input type="file" id="fileInput" multiple />
    </section>

    <section class="queue" id="uploadQueue">
      <div class="queue-title">
        <span>Yükleme Durumu</span>
        <button class="btn btn-sm btn-ghost" id="clearQueueBtn">Temizle</button>
      </div>
      <div id="queueList"></div>
    </section>

    <section class="controls-card">
      <div class="toolbar-row">
        <div class="crumbs" id="breadcrumbs"></div>
        <input type="search" class="search-input" id="searchInput" placeholder="Bu klasörde ara..." />
      </div>

      <div class="toolbar-row">
        <div class="chips" id="typeChips">
          <button class="chip active" data-filter="all">Tümü</button>
          <button class="chip" data-filter="folder">Klasör</button>
          <button class="chip" data-filter="image">Resim</button>
          <button class="chip" data-filter="video">Video</button>
          <button class="chip" data-filter="audio">Müzik</button>
          <button class="chip" data-filter="apk">APK</button>
          <button class="chip" data-filter="doc">Belge</button>
        </div>
      </div>

      <div class="toolbar-row">
        <label class="select-all-label">
          <input type="checkbox" id="selectAllChk" />
          <span id="itemCountLabel">Tümünü Seç</span>
        </label>

        <div class="sort-group">
          <select id="sortSelect" class="select-input" title="Sıralama">
            <option value="name">İsme göre</option>
            <option value="date">Tarihe göre</option>
            <option value="size">Boyuta göre</option>
            <option value="type">Türüne göre</option>
          </select>
          <button class="btn btn-sm" id="sortDirBtn" title="Sıralama yönü">&#8593; Artan</button>

          <div class="view-group" id="viewBtns">
            <button class="btn btn-sm" data-view="list" title="Ayrıntılı liste">&#9776; Ayrıntılı</button>
            <button class="btn btn-sm" data-view="small" title="Küçük simgeler">&#9642; Küçük</button>
            <button class="btn btn-sm" data-view="large" title="Büyük simgeler">&#9635; Büyük</button>
          </div>
        </div>
      </div>
    </section>

    <section class="list-card" id="fileList">
      <div class="list-empty">Dosyalar yükleniyor...</div>
    </section>
  </main>

  <div class="bulk-bar" id="bulkBar">
    <span class="bulk-count" id="bulkCount">0 seçildi</span>
    <button class="btn btn-sm" id="bulkMoveBtn">Taşı</button>
    <button class="btn btn-sm btn-danger" id="bulkDeleteBtn">Seçilenleri Sil</button>
    <button class="btn btn-sm btn-ghost" id="bulkClearBtn">Vazgeç</button>
  </div>

  <div class="modal-backdrop" id="moveModal">
    <div class="modal">
      <h3 id="moveTitle">Hedef Klasör Seç</h3>
      <div class="modal-path" id="movePathLabel">/</div>
      <div class="modal-dirs" id="moveDirsList"></div>
      <div class="modal-footer">
        <button class="btn btn-sm" id="moveNewFolderBtn">+ Yeni Klasör</button>
        <button class="btn btn-sm btn-ghost" id="moveCancelBtn">İptal</button>
        <button class="btn btn-sm btn-primary" id="moveConfirmBtn">Buraya Taşı</button>
      </div>
    </div>
  </div>

  <div class="toast" id="toast"></div>

<script>
(function() {
  var currentPath = '';
  var rootName = 'Paylaşılan Klasör';
  var cachedItems = [];
  var selectedPaths = {};
  var activeFilter = 'all';
  var sortBy = localStorage.getItem('dp_sortBy') || 'name';
  var sortAsc = localStorage.getItem('dp_sortAsc') !== '0';
  var viewMode = localStorage.getItem('dp_viewMode') || 'list';

  // Move modal state
  var moveSources = [];
  var moveBrowsePath = '';

  var dropzone = document.getElementById('dropzone');
  var fileInput = document.getElementById('fileInput');
  var pickFilesBtn = document.getElementById('pickFilesBtn');
  var uploadQueue = document.getElementById('uploadQueue');
  var queueList = document.getElementById('queueList');
  var clearQueueBtn = document.getElementById('clearQueueBtn');
  var fileListEl = document.getElementById('fileList');
  var breadcrumbsEl = document.getElementById('breadcrumbs');
  var rootLabelEl = document.getElementById('rootLabel');
  var searchInput = document.getElementById('searchInput');
  var newFolderBtn = document.getElementById('newFolderBtn');
  var refreshBtn = document.getElementById('refreshBtn');
  var logoutBtn = document.getElementById('logoutBtn');
  var sortSelect = document.getElementById('sortSelect');
  var sortDirBtn = document.getElementById('sortDirBtn');
  var selectAllChk = document.getElementById('selectAllChk');
  var itemCountLabel = document.getElementById('itemCountLabel');
  var bulkBar = document.getElementById('bulkBar');
  var bulkCount = document.getElementById('bulkCount');
  var bulkMoveBtn = document.getElementById('bulkMoveBtn');
  var bulkDeleteBtn = document.getElementById('bulkDeleteBtn');
  var bulkClearBtn = document.getElementById('bulkClearBtn');
  var moveModal = document.getElementById('moveModal');
  var moveTitle = document.getElementById('moveTitle');
  var movePathLabel = document.getElementById('movePathLabel');
  var moveDirsList = document.getElementById('moveDirsList');
  var moveNewFolderBtn = document.getElementById('moveNewFolderBtn');
  var moveCancelBtn = document.getElementById('moveCancelBtn');
  var moveConfirmBtn = document.getElementById('moveConfirmBtn');
  var toastEl = document.getElementById('toast');
  var toastTimer = null;

  sortSelect.value = sortBy;
  updateSortDirButton();
  updateViewButtons();

  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function() { toastEl.classList.remove('show'); }, 2800);
  }

  function formatBytes(b) {
    if (b < 1024) return b + ' B';
    var kb = b / 1024;
    if (kb < 1024) return kb.toFixed(1) + ' KB';
    var mb = kb / 1024;
    if (mb < 1024) return mb.toFixed(1) + ' MB';
    return (mb / 1024).toFixed(2) + ' GB';
  }

  function formatDate(ms) {
    if (!ms) return '';
    try {
      return new Date(ms).toLocaleString('tr-TR', {
        day: '2-digit', month: '2-digit', year: 'numeric',
        hour: '2-digit', minute: '2-digit'
      });
    } catch (e) { return ''; }
  }

  function getCategory(item) {
    if (item.isDirectory) return 'folder';
    var m = (item.mimeType || '').toLowerCase();
    var n = (item.name || '').toLowerCase();
    if (n.endsWith('.apk') || m === 'application/vnd.android.package-archive') return 'apk';
    if (m.indexOf('image/') === 0) return 'image';
    if (m.indexOf('video/') === 0) return 'video';
    if (m.indexOf('audio/') === 0) return 'audio';
    if (n.endsWith('.pdf') || m === 'application/pdf' || m.indexOf('text/') === 0 ||
        n.endsWith('.doc') || n.endsWith('.docx') || n.endsWith('.xls') || n.endsWith('.xlsx') ||
        n.endsWith('.ppt') || n.endsWith('.pptx') || n.endsWith('.txt') || n.endsWith('.md')) return 'doc';
    return 'other';
  }

  function getExt(name) {
    var idx = (name || '').lastIndexOf('.');
    return idx > 0 ? name.slice(idx + 1).toLowerCase() : '';
  }

  function iconFor(item) {
    var cat = getCategory(item);
    if (cat === 'folder') return '&#128193;';
    if (cat === 'image') return '&#128444;';
    if (cat === 'video') return '&#127916;';
    if (cat === 'audio') return '&#127925;';
    if (cat === 'apk') return '&#129302;';
    if (cat === 'doc') return '&#128196;';
    var ext = getExt(item.name);
    if (ext === 'zip' || ext === 'rar' || ext === '7z' || ext === 'tar' || ext === 'gz') return '&#128230;';
    return '&#128209;';
  }

  function isPreviewable(item) {
    if (item.isDirectory) return false;
    var m = (item.mimeType || '').toLowerCase();
    return m.indexOf('image/') === 0 || m.indexOf('video/') === 0 || m.indexOf('audio/') === 0 || m === 'application/pdf' || m.indexOf('text/') === 0;
  }

  function updateSortDirButton() {
    sortDirBtn.innerHTML = sortAsc ? '&#8593; Artan' : '&#8595; Azalan';
  }

  function updateViewButtons() {
    var btns = document.querySelectorAll('#viewBtns button');
    btns.forEach(function(b) {
      b.classList.toggle('active', b.getAttribute('data-view') === viewMode);
    });
  }

  function getVisibleItems() {
    var query = (searchInput.value || '').trim().toLowerCase();
    var list = cachedItems.filter(function(item) {
      if (query && item.name.toLowerCase().indexOf(query) === -1) return false;
      if (activeFilter !== 'all' && getCategory(item) !== activeFilter) return false;
      return true;
    });

    var dir = sortAsc ? 1 : -1;
    list.sort(function(a, b) {
      if (a.isDirectory !== b.isDirectory) return a.isDirectory ? -1 : 1;
      var cmp = 0;
      if (sortBy === 'date') {
        cmp = (a.lastModified || 0) - (b.lastModified || 0);
      } else if (sortBy === 'size') {
        cmp = (a.size || 0) - (b.size || 0);
      } else if (sortBy === 'type') {
        var ta = getCategory(a) + ':' + getExt(a);
        var tb = getCategory(b) + ':' + getExt(b);
        cmp = ta.localeCompare(tb, 'tr');
      } else {
        cmp = a.name.localeCompare(b.name, 'tr', { numeric: true, sensitivity: 'base' });
      }
      if (cmp === 0) {
        cmp = a.name.localeCompare(b.name, 'tr', { numeric: true, sensitivity: 'base' });
      }
      return cmp * dir;
    });
    return list;
  }

  function updateBulkBar(visibleItems) {
    var keys = Object.keys(selectedPaths);
    var count = keys.length;
    bulkCount.textContent = count + ' öğe seçildi';
    bulkBar.classList.toggle('visible', count > 0);
    if (visibleItems) {
      itemCountLabel.textContent = 'Tümünü Seç (' + visibleItems.length + ')';
      var allSelected = visibleItems.length > 0 && visibleItems.every(function(it) { return !!selectedPaths[it.relativePath]; });
      selectAllChk.checked = allSelected;
    }
  }

  function toggleSelection(relPath, checked) {
    if (checked) selectedPaths[relPath] = true;
    else delete selectedPaths[relPath];
    renderList();
  }

  function clearSelection() {
    selectedPaths = {};
    renderList();
  }

  function loadList(path) {
    currentPath = path || '';
    selectedPaths = {};
    fetch('/api/list?path=' + encodeURIComponent(currentPath))
      .then(function(res) {
        if (res.status === 401) { window.location.href = '/'; throw new Error('unauthorized'); }
        if (!res.ok) throw new Error('list_failed');
        return res.json();
      })
      .then(function(data) {
        rootName = data.rootName || 'Paylaşılan Klasör';
        rootLabelEl.textContent = 'Klasör: ' + rootName;
        cachedItems = data.items || [];
        renderBreadcrumbs();
        renderList();
      })
      .catch(function(err) {
        if (err && err.message === 'unauthorized') return;
        fileListEl.innerHTML = '<div class="list-empty">Klasör okunamadı. Lütfen bağlantıyı kontrol edin.</div>';
      });
  }

  function renderBreadcrumbs() {
    breadcrumbsEl.innerHTML = '';
    var parts = currentPath ? currentPath.split('/') : [];

    var rootSpan = document.createElement('span');
    rootSpan.className = 'crumb' + (parts.length === 0 ? ' current' : '');
    rootSpan.textContent = rootName;
    if (parts.length > 0) rootSpan.addEventListener('click', function() { loadList(''); });
    breadcrumbsEl.appendChild(rootSpan);

    var acc = '';
    parts.forEach(function(part, idx) {
      var sep = document.createElement('span');
      sep.className = 'crumb-sep';
      sep.textContent = '/';
      breadcrumbsEl.appendChild(sep);

      acc = acc ? (acc + '/' + part) : part;
      var target = acc;
      var el = document.createElement('span');
      var isLast = idx === parts.length - 1;
      el.className = 'crumb' + (isLast ? ' current' : '');
      el.textContent = part;
      if (!isLast) el.addEventListener('click', function() { loadList(target); });
      breadcrumbsEl.appendChild(el);
    });
  }

  function createThumbElement(item, thumbSize) {
    var img = document.createElement('img');
    img.loading = 'lazy';
    img.alt = item.name;
    img.src = '/api/thumb?path=' + encodeURIComponent(item.relativePath) + '&size=' + thumbSize;
    img.onerror = function() {
      var parent = img.parentElement;
      if (parent) {
        parent.innerHTML = iconFor(item);
      }
    };
    return img;
  }

  function renameItem(item) {
    var newName = prompt('Yeni ad:', item.name);
    if (!newName || !newName.trim() || newName.trim() === item.name) return;
    fetch('/api/rename?path=' + encodeURIComponent(item.relativePath) + '&newName=' + encodeURIComponent(newName.trim()), { method: 'POST' })
      .then(function(res) {
        if (res.status === 401) { window.location.href = '/'; return; }
        if (res.ok) {
          showToast('Ad değiştirildi: ' + newName.trim());
          loadList(currentPath);
        } else {
          showToast('Ad değiştirilemedi.');
        }
      });
  }

  function deleteSingle(item) {
    if (!confirm('"' + item.name + '" silinsin mi?')) return;
    fetch('/api/delete?path=' + encodeURIComponent(item.relativePath), { method: 'DELETE' })
      .then(function(res) {
        if (res.status === 401) { window.location.href = '/'; return; }
        if (res.ok) {
          showToast('Silindi: ' + item.name);
          loadList(currentPath);
        } else {
          showToast('Silme başarısız oldu.');
        }
      });
  }

  function openItemAction(item) {
    if (item.isDirectory) {
      loadList(item.relativePath);
    } else if (isPreviewable(item)) {
      window.open('/api/download?inline=1&path=' + encodeURIComponent(item.relativePath), '_blank');
    } else {
      window.location.href = '/api/download?path=' + encodeURIComponent(item.relativePath);
    }
  }

  function renderList() {
    var filtered = getVisibleItems();
    updateBulkBar(filtered);

    fileListEl.innerHTML = '';
    if (filtered.length === 0) {
      fileListEl.innerHTML = '<div class="list-empty">' +
        (searchInput.value.trim() || activeFilter !== 'all'
          ? 'Filtrenizle eşleşen dosya yok.'
          : 'Bu klasör boş. Yukarıdan dosya yükleyebilirsiniz.') + '</div>';
      return;
    }

    if (viewMode === 'list') {
      renderDetailedList(filtered);
    } else {
      renderGrid(filtered, viewMode);
    }
  }

  function renderDetailedList(items) {
    items.forEach(function(item) {
      var isSel = !!selectedPaths[item.relativePath];
      var row = document.createElement('div');
      row.className = 'item-row' + (isSel ? ' selected' : '');

      var chk = document.createElement('input');
      chk.type = 'checkbox';
      chk.className = 'item-chk';
      chk.checked = isSel;
      chk.addEventListener('change', function() { toggleSelection(item.relativePath, chk.checked); });

      var left = document.createElement('div');
      left.className = 'item-left';
      left.addEventListener('click', function() { openItemAction(item); });

      var ico = document.createElement('div');
      ico.className = 'item-ico';
      if (item.hasThumb) {
        ico.appendChild(createThumbElement(item, 128));
      } else {
        ico.innerHTML = iconFor(item);
      }

      var info = document.createElement('div');
      info.className = 'item-info';

      var nameEl = document.createElement('div');
      nameEl.className = 'item-name';
      nameEl.textContent = item.name;

      var ext = getExt(item.name);
      var extText = (!item.isDirectory && ext) ? (ext.toUpperCase() + ' • ') : '';
      var subEl = document.createElement('div');
      subEl.className = 'item-sub';
      subEl.textContent = item.isDirectory
        ? ('Klasör' + (item.lastModified ? ' • ' + formatDate(item.lastModified) : ''))
        : (extText + formatBytes(item.size) + (item.lastModified ? ' • ' + formatDate(item.lastModified) : ''));

      info.appendChild(nameEl);
      info.appendChild(subEl);
      left.appendChild(ico);
      left.appendChild(info);

      var actions = document.createElement('div');
      actions.className = 'item-actions';

      if (item.isDirectory) {
        var openBtn = document.createElement('button');
        openBtn.className = 'btn btn-sm';
        openBtn.textContent = 'Aç';
        openBtn.addEventListener('click', function() { loadList(item.relativePath); });
        actions.appendChild(openBtn);
      } else {
        if (isPreviewable(item)) {
          var prevA = document.createElement('a');
          prevA.className = 'btn btn-sm';
          prevA.textContent = 'Aç';
          prevA.target = '_blank';
          prevA.href = '/api/download?inline=1&path=' + encodeURIComponent(item.relativePath);
          actions.appendChild(prevA);
        }
        var dlA = document.createElement('a');
        dlA.className = 'btn btn-sm btn-primary';
        dlA.textContent = 'İndir';
        dlA.href = '/api/download?path=' + encodeURIComponent(item.relativePath);
        actions.appendChild(dlA);
      }

      var moveBtn = document.createElement('button');
      moveBtn.className = 'btn btn-sm';
      moveBtn.textContent = 'Taşı';
      moveBtn.addEventListener('click', function() { openMoveModal([item.relativePath]); });
      actions.appendChild(moveBtn);

      var renBtn = document.createElement('button');
      renBtn.className = 'btn btn-sm';
      renBtn.textContent = 'Ad Değiştir';
      renBtn.addEventListener('click', function() { renameItem(item); });
      actions.appendChild(renBtn);

      var delBtn = document.createElement('button');
      delBtn.className = 'btn btn-sm btn-danger';
      delBtn.textContent = 'Sil';
      delBtn.addEventListener('click', function() { deleteSingle(item); });
      actions.appendChild(delBtn);

      row.appendChild(chk);
      row.appendChild(left);
      row.appendChild(actions);
      fileListEl.appendChild(row);
    });
  }

  function renderGrid(items, mode) {
    var wrap = document.createElement('div');
    wrap.className = 'grid-wrap ' + mode;
    var thumbSize = mode === 'large' ? 320 : 160;

    items.forEach(function(item) {
      var isSel = !!selectedPaths[item.relativePath];
      var tile = document.createElement('div');
      tile.className = 'tile' + (isSel ? ' selected' : '');

      var chkWrap = document.createElement('div');
      chkWrap.className = 'tile-chk';
      var chk = document.createElement('input');
      chk.type = 'checkbox';
      chk.className = 'item-chk';
      chk.checked = isSel;
      chk.addEventListener('change', function() { toggleSelection(item.relativePath, chk.checked); });
      chkWrap.appendChild(chk);

      var preview = document.createElement('div');
      preview.className = 'tile-preview';
      preview.addEventListener('click', function() { openItemAction(item); });

      if (item.hasThumb) {
        preview.appendChild(createThumbElement(item, thumbSize));
      } else {
        preview.innerHTML = iconFor(item);
      }

      var ext = getExt(item.name);
      if (!item.isDirectory && ext) {
        var badge = document.createElement('span');
        badge.className = 'tile-badge';
        badge.textContent = ext.slice(0, 5);
        preview.appendChild(badge);
      }

      var body = document.createElement('div');
      body.className = 'tile-body';

      var nameEl = document.createElement('div');
      nameEl.className = 'tile-name';
      nameEl.title = item.name;
      nameEl.textContent = item.name;
      nameEl.addEventListener('click', function() { openItemAction(item); });

      var metaEl = document.createElement('div');
      metaEl.className = 'tile-meta';
      metaEl.textContent = item.isDirectory
        ? 'Klasör'
        : (formatBytes(item.size) + (mode === 'large' && item.lastModified ? ' • ' + formatDate(item.lastModified) : ''));

      var actions = document.createElement('div');
      actions.className = 'tile-actions';

      if (!item.isDirectory) {
        var dlA = document.createElement('a');
        dlA.className = 'btn btn-sm btn-primary';
        dlA.textContent = 'İndir';
        dlA.href = '/api/download?path=' + encodeURIComponent(item.relativePath);
        actions.appendChild(dlA);
      }
      var moveBtn = document.createElement('button');
      moveBtn.className = 'btn btn-sm';
      moveBtn.textContent = 'Taşı';
      moveBtn.addEventListener('click', function() { openMoveModal([item.relativePath]); });
      actions.appendChild(moveBtn);

      if (mode === 'large') {
        var renBtn = document.createElement('button');
        renBtn.className = 'btn btn-sm';
        renBtn.textContent = 'Ad';
        renBtn.addEventListener('click', function() { renameItem(item); });
        actions.appendChild(renBtn);
      }

      var delBtn = document.createElement('button');
      delBtn.className = 'btn btn-sm btn-danger';
      delBtn.textContent = 'Sil';
      delBtn.addEventListener('click', function() { deleteSingle(item); });
      actions.appendChild(delBtn);

      body.appendChild(nameEl);
      body.appendChild(metaEl);
      body.appendChild(actions);

      tile.appendChild(chkWrap);
      tile.appendChild(preview);
      tile.appendChild(body);
      wrap.appendChild(tile);
    });

    fileListEl.appendChild(wrap);
  }

  // Move modal functions
  function openMoveModal(sources) {
    moveSources = sources;
    moveBrowsePath = currentPath;
    moveTitle.textContent = sources.length === 1
      ? ('Taşı: ' + sources[0].split('/').pop())
      : (sources.length + ' öğeyi taşı');
    moveModal.classList.add('open');
    loadMoveDirs(moveBrowsePath);
  }

  function closeMoveModal() {
    moveModal.classList.remove('open');
    moveSources = [];
  }

  function loadMoveDirs(dirPath) {
    moveBrowsePath = dirPath || '';
    movePathLabel.textContent = rootName + (moveBrowsePath ? '/' + moveBrowsePath : '');
    moveDirsList.innerHTML = '<div class="modal-dir-item">Yükleniyor...</div>';

    fetch('/api/list?path=' + encodeURIComponent(moveBrowsePath))
      .then(function(res) { return res.json(); })
      .then(function(data) {
        moveDirsList.innerHTML = '';
        if (moveBrowsePath) {
          var up = document.createElement('div');
          up.className = 'modal-dir-item';
          up.innerHTML = '&#11013;&#65039; <strong>Üst Klasör (..)</strong>';
          up.addEventListener('click', function() {
            var idx = moveBrowsePath.lastIndexOf('/');
            loadMoveDirs(idx > 0 ? moveBrowsePath.slice(0, idx) : '');
          });
          moveDirsList.appendChild(up);
        }

        var dirs = (data.items || []).filter(function(it) {
          if (!it.isDirectory) return false;
          // Exclude selected source folders themselves
          return moveSources.indexOf(it.relativePath) === -1;
        });

        if (dirs.length === 0) {
          var empty = document.createElement('div');
          empty.className = 'modal-dir-item';
          empty.style.color = '#94a3b8';
          empty.textContent = 'Bu konumda alt klasör yok.';
          moveDirsList.appendChild(empty);
        } else {
          dirs.forEach(function(d) {
            var el = document.createElement('div');
            el.className = 'modal-dir-item';
            el.innerHTML = '&#128193; ' + d.name;
            el.addEventListener('click', function() { loadMoveDirs(d.relativePath); });
            moveDirsList.appendChild(el);
          });
        }
      });
  }

  moveCancelBtn.addEventListener('click', closeMoveModal);
  moveNewFolderBtn.addEventListener('click', function() {
    var name = prompt('Yeni klasör adı:');
    if (!name || !name.trim()) return;
    fetch('/api/mkdir?path=' + encodeURIComponent(moveBrowsePath) + '&name=' + encodeURIComponent(name.trim()), { method: 'POST' })
      .then(function(res) {
        if (res.ok) loadMoveDirs(moveBrowsePath);
        else showToast('Klasör oluşturulamadı');
      });
  });

  moveConfirmBtn.addEventListener('click', function() {
    var targets = moveSources.slice();
    var destDir = moveBrowsePath;
    closeMoveModal();
    var moved = 0;
    var failed = 0;

    function next(i) {
      if (i >= targets.length) {
        showToast(moved + ' öğe taşındı' + (failed > 0 ? (' (' + failed + ' başarısız)') : ''));
        loadList(currentPath);
        return;
      }
      fetch('/api/move?path=' + encodeURIComponent(targets[i]) + '&targetDir=' + encodeURIComponent(destDir), { method: 'POST' })
        .then(function(res) {
          if (res.ok) moved++; else failed++;
          next(i + 1);
        })
        .catch(function() { failed++; next(i + 1); });
    }
    next(0);
  });

  // Bulk actions
  selectAllChk.addEventListener('change', function() {
    var visible = getVisibleItems();
    if (selectAllChk.checked) {
      visible.forEach(function(it) { selectedPaths[it.relativePath] = true; });
    } else {
      visible.forEach(function(it) { delete selectedPaths[it.relativePath]; });
    }
    renderList();
  });

  bulkClearBtn.addEventListener('click', clearSelection);
  bulkMoveBtn.addEventListener('click', function() {
    var paths = Object.keys(selectedPaths);
    if (paths.length > 0) openMoveModal(paths);
  });
  bulkDeleteBtn.addEventListener('click', function() {
    var paths = Object.keys(selectedPaths);
    if (paths.length === 0) return;
    if (!confirm('Seçilen ' + paths.length + ' öğe kalıcı olarak silinsin mi?')) return;
    var deleted = 0;
    var failed = 0;
    function next(i) {
      if (i >= paths.length) {
        showToast(deleted + ' öğe silindi' + (failed > 0 ? (' (' + failed + ' başarısız)') : ''));
        loadList(currentPath);
        return;
      }
      fetch('/api/delete?path=' + encodeURIComponent(paths[i]), { method: 'DELETE' })
        .then(function(res) {
          if (res.ok) deleted++; else failed++;
          next(i + 1);
        })
        .catch(function() { failed++; next(i + 1); });
    }
    next(0);
  });

  // Sort, Filter & View listeners
  sortSelect.addEventListener('change', function() {
    sortBy = sortSelect.value;
    localStorage.setItem('dp_sortBy', sortBy);
    renderList();
  });
  sortDirBtn.addEventListener('click', function() {
    sortAsc = !sortAsc;
    localStorage.setItem('dp_sortAsc', sortAsc ? '1' : '0');
    updateSortDirButton();
    renderList();
  });
  document.querySelectorAll('#viewBtns button').forEach(function(btn) {
    btn.addEventListener('click', function() {
      viewMode = btn.getAttribute('data-view');
      localStorage.setItem('dp_viewMode', viewMode);
      updateViewButtons();
      renderList();
    });
  });
  document.querySelectorAll('#typeChips .chip').forEach(function(chip) {
    chip.addEventListener('click', function() {
      activeFilter = chip.getAttribute('data-filter');
      document.querySelectorAll('#typeChips .chip').forEach(function(c) { c.classList.remove('active'); });
      chip.classList.add('active');
      renderList();
    });
  });

  // Upload logic
  function uploadFiles(files) {
    if (!files || files.length === 0) return;
    uploadQueue.classList.add('visible');
    var list = Array.prototype.slice.call(files);
    var targetDir = currentPath;

    function next(idx) {
      if (idx >= list.length) { loadList(currentPath); return; }
      uploadOne(list[idx], targetDir, function() { next(idx + 1); });
    }
    next(0);
  }

  function uploadOne(file, targetDir, onDone) {
    var row = document.createElement('div');
    row.className = 'upload-row';
    var meta = document.createElement('div');
    meta.className = 'upload-meta';
    var nameSpan = document.createElement('span');
    nameSpan.className = 'upload-name';
    nameSpan.textContent = file.name + ' (' + formatBytes(file.size) + ')';
    var statusSpan = document.createElement('span');
    statusSpan.className = 'upload-status';
    statusSpan.textContent = 'Başlıyor...';
    meta.appendChild(nameSpan);
    meta.appendChild(statusSpan);

    var barBg = document.createElement('div');
    barBg.className = 'bar-bg';
    var barFill = document.createElement('div');
    barFill.className = 'bar-fill';
    barBg.appendChild(barFill);

    row.appendChild(meta);
    row.appendChild(barBg);
    queueList.insertBefore(row, queueList.firstChild);

    var xhr = new XMLHttpRequest();
    var url = '/api/upload?path=' + encodeURIComponent(targetDir) + '&name=' + encodeURIComponent(file.name);
    xhr.open('PUT', url, true);
    if (file.type) xhr.setRequestHeader('Content-Type', file.type);

    xhr.upload.onprogress = function(e) {
      if (e.lengthComputable && e.total > 0) {
        var pct = Math.round((e.loaded / e.total) * 100);
        barFill.style.width = pct + '%';
        statusSpan.textContent = 'Yükleniyor %' + pct;
      }
    };
    xhr.onload = function() {
      if (xhr.status === 401) { window.location.href = '/'; return; }
      if (xhr.status >= 200 && xhr.status < 300) {
        barFill.style.width = '100%';
        statusSpan.textContent = 'Tamamlandı';
        statusSpan.classList.add('done');
        showToast('Yüklendi: ' + file.name);
      } else {
        statusSpan.textContent = 'Hata (' + xhr.status + ')';
        statusSpan.classList.add('err');
      }
      onDone();
    };
    xhr.onerror = function() {
      statusSpan.textContent = 'Bağlantı hatası';
      statusSpan.classList.add('err');
      onDone();
    };
    xhr.send(file);
  }

  pickFilesBtn.addEventListener('click', function() { fileInput.click(); });
  fileInput.addEventListener('change', function() { uploadFiles(fileInput.files); fileInput.value = ''; });
  clearQueueBtn.addEventListener('click', function() { queueList.innerHTML = ''; uploadQueue.classList.remove('visible'); });

  ['dragenter', 'dragover'].forEach(function(ev) {
    window.addEventListener(ev, function(e) { e.preventDefault(); dropzone.classList.add('drag-over'); });
  });
  ['dragleave', 'drop'].forEach(function(ev) {
    window.addEventListener(ev, function(e) {
      e.preventDefault();
      if (ev === 'drop' || e.relatedTarget === null) dropzone.classList.remove('drag-over');
    });
  });
  window.addEventListener('drop', function(e) {
    e.preventDefault();
    dropzone.classList.remove('drag-over');
    if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length > 0) uploadFiles(e.dataTransfer.files);
  });

  searchInput.addEventListener('input', renderList);
  refreshBtn.addEventListener('click', function() { loadList(currentPath); showToast('Liste yenilendi'); });

  newFolderBtn.addEventListener('click', function() {
    var name = prompt('Yeni klasör adı:');
    if (!name || !name.trim()) return;
    fetch('/api/mkdir?path=' + encodeURIComponent(currentPath) + '&name=' + encodeURIComponent(name.trim()), { method: 'POST' })
      .then(function(res) {
        if (res.status === 401) { window.location.href = '/'; return; }
        if (res.ok) { showToast('Klasör oluşturuldu: ' + name.trim()); loadList(currentPath); }
        else showToast('Klasör oluşturulamadı.');
      });
  });

  if (logoutBtn) {
    logoutBtn.addEventListener('click', function() {
      fetch('/api/logout', { method: 'POST' }).then(function() { window.location.href = '/'; });
    });
  }

  loadList('');
})();
</script>
</body>
</html>"""
    }
}
