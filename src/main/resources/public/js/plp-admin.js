// Used by all admin pages: questions before a click, search in the lists, popups.

// ── Question before a form is sent: data-confirm on the button or the form ──

document.addEventListener('submit', function (e)
{
  var question = e.submitter && e.submitter.dataset.confirm || e.target.dataset.confirm;
  if (question && !confirm(question)) e.preventDefault();
});

// ── Search: the server searches, only the list with the id in data-results is replaced ──

var SEARCH_DELAY_MS = 250;

document.querySelectorAll('form.search').forEach(function (form)
{
  var timer;
  var latest = 0;

  async function search()
  {
    var number = ++latest;
    var id     = form.dataset.results;
    var url    = form.action + '?' + new URLSearchParams(new FormData(form));
    try
    {
      var response = await fetch(url);
      if (!response.ok)
      {
        location.reload();   // the session has expired
        return;
      }
      var found = new DOMParser().parseFromString(await response.text(), 'text/html').getElementById(id);
      if (number === latest && found) document.getElementById(id).replaceWith(found);
    }
    catch (ignored)
    {
      // no connection: the list stays as it is, the next letter searches again
    }
  }

  form.addEventListener('input', function ()
  {
    clearTimeout(timer);
    timer = setTimeout(search, SEARCH_DELAY_MS);
  });
  form.addEventListener('submit', function (e)
  {
    e.preventDefault();
    clearTimeout(timer);
    search();
  });
});

// ── Popups: closed with the X, a click beside it or Escape ──────────────────

function openDialog(id)
{
  var dialog = document.getElementById(id);
  dialog.style.display = 'flex';
  dialog.querySelector('.close').focus();
}

function closeDialogs()
{
  document.querySelectorAll('.dialog').forEach(function (dialog) { dialog.style.display = 'none'; });
}

document.querySelectorAll('.dialog').forEach(function (dialog)
{
  dialog.addEventListener('click', function (e)
  {
    if (e.target === dialog || e.target.closest('.close')) closeDialogs();
  });
});
document.addEventListener('keydown', function (e)
{
  if (e.key === 'Escape') closeDialogs();
});

// ── UUID generator in the navigation ────────────────────────────────────────

function newUuid()
{
  document.getElementById('uuid-display').textContent  = crypto.randomUUID();
  var btn = document.getElementById('uuid-copy-btn');
  btn.textContent = btn.dataset.copy;
}

function copyUuid()
{
  navigator.clipboard.writeText(document.getElementById('uuid-display').textContent).then(function ()
  {
    var btn = document.getElementById('uuid-copy-btn');
    btn.textContent = btn.dataset.copied;
    setTimeout(function () { btn.textContent = btn.dataset.copy; }, 2000);
  });
}

document.getElementById('uuid-open').addEventListener('click', function ()
{
  newUuid();
  openDialog('uuid-modal');
});
document.getElementById('uuid-new').addEventListener('click', newUuid);
document.getElementById('uuid-copy-btn').addEventListener('click', copyUuid);
