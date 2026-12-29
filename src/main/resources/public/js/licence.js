// page Licence: copies the lines with the new token
var copyButton = document.getElementById('licence-copy');
if (copyButton) copyButton.addEventListener('click', function ()
{
  navigator.clipboard.writeText(document.getElementById('licence-lines').value).then(function ()
  {
    copyButton.textContent = copyButton.dataset.copied;
    setTimeout(function () { copyButton.textContent = copyButton.dataset.copy; }, 2000);
  });
});
