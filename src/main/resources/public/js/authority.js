// Certificate Authorities: the file with the private key is dropped or chosen, its text goes into the field.

document.querySelectorAll('.key-form').forEach(function (form)
{
  var field = form.querySelector('textarea');
  var file  = form.querySelector('input[type=file]');

  async function read(files)
  {
    if (files.length) field.value = await files[0].text();
  }

  form.addEventListener('dragover', function (e)
  {
    e.preventDefault();
    form.classList.add('drop');
  });
  form.addEventListener('dragleave', function (e)
  {
    if (!form.contains(e.relatedTarget)) form.classList.remove('drop');
  });
  form.addEventListener('drop', function (e)
  {
    form.classList.remove('drop');
    if (!e.dataTransfer.files.length) return;   // dropped text: the browser inserts it itself
    e.preventDefault();
    read(e.dataTransfer.files);
  });
  form.querySelector('.key-choose').addEventListener('click', function () { file.click(); });
  file.addEventListener('change', function ()
  {
    read(file.files);
    file.value = '';
  });
});
