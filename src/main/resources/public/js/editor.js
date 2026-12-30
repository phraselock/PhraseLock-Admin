// Configuration files: comments gray, settings bold. A text field cannot format parts of its text, so the same text
// lies formatted behind the field and the text of the field itself is transparent.

document.querySelectorAll('textarea.editor').forEach(function (field)
{
  var box  = document.createElement('div');
  var back = document.createElement('pre');
  box.className  = 'editor-box';
  back.className = 'editor-back';
  back.setAttribute('aria-hidden', 'true');
  field.before(box);
  box.append(back, field);

  function draw()
  {
    back.replaceChildren(...field.value.split('\n').map(function (line)
    {
      var span = document.createElement('span');
      span.className   = /^\s*[#!]/.test(line) ? 'comment' : 'setting';
      span.textContent = line + '\n';
      return span;
    }));
    follow();
  }

  function follow()
  {
    // without the scrollbar, otherwise the lines would wrap at different places
    back.style.width = field.clientWidth + 'px';
    back.scrollTop   = field.scrollTop;
  }

  field.addEventListener('input', draw);
  field.addEventListener('scroll', follow);
  new ResizeObserver(follow).observe(field);
  draw();
});
