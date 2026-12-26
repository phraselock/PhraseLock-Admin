// FIDO keys of a user: change the display name in the table.

function setEdit(row, on)
{
  row.querySelector('.dn-text').hidden      = on;
  row.querySelector('.dn-input').hidden     = !on;
  row.querySelector('.btn-edit').hidden     = on;
  row.querySelector('.edit-actions').hidden = !on;
}

document.querySelectorAll('.btn-edit').forEach(function (btn)
{
  btn.addEventListener('click', function () { setEdit(btn.closest('tr'), true); });
});

document.querySelectorAll('.btn-cancel').forEach(function (btn)
{
  btn.addEventListener('click', function ()
  {
    var row = btn.closest('tr');
    row.querySelector('.dn-input').value = row.querySelector('.dn-text').textContent.trim();
    setEdit(row, false);
  });
});

// copy the visible input into the hidden field before the form is sent
document.querySelectorAll('.form-rename').forEach(function (f)
{
  f.addEventListener('submit', function ()
  {
    f.querySelector('.dn-value').value = f.closest('tr').querySelector('.dn-input').value.trim();
  });
});
