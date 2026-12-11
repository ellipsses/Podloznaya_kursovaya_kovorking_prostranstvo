import { api, session } from './auth.js';

const main = document.querySelector('#main');
const navigation = document.querySelector('#navigation');
const account = document.querySelector('#account');
const dialog = document.querySelector('#dialog');
const dialogTitle = document.querySelector('#dialog-title');
const dialogBody = document.querySelector('#dialog-body');
const notice = document.querySelector('#notice');
const roles = { CLIENT: 'Клиент', MANAGER: 'Менеджер', ADMIN: 'Администратор' };
const types = { OPEN_DESK: 'Свободный стол', FIXED_DESK: 'Закреплённый стол', MEETING_ROOM: 'Переговорная', OFFICE: 'Кабинет' };
const statuses = { NEW: 'Новая', CONFIRMED: 'Подтверждена', CANCEL_REQUESTED: 'Запрошена отмена', COMPLETED: 'Завершена', CANCELLED: 'Отменена' };
const decisions = { REJECT_REQUEST: 'Отклонена', APPROVE_FREE: 'Одобрена без удержания', APPROVE_WITH_PENALTY: 'Одобрена с удержанием', EXPIRED: 'Отклонена по истечении срока' };
const currency = new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB' });
const workspacePhotos = {
  'OS-01': '/images/window-desk.png',
  'OS-03': '/images/two-desks-with-monitors.png',
  'MR-01': '/images/meeting-north.png',
  'MR-02': '/images/meeting-east.png',
  'OF-01': '/images/office.png',
  'OS-02': '/images/monitor-desk.png',
  'QD-01': '/images/quiet-desk.png'
};

function workspacePhoto(code, className) {
  const source = workspacePhotos[code];
  if (!source) return null;
  const photo = el('img', null, className);
  photo.src = source;
  photo.alt = 'Фотография места ' + code;
  photo.loading = 'lazy';
  return photo;
}
let user = null;
let references;
let currentView;
let navigationVersion = 0;
let messageTimer;

function el(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined && text !== null) node.textContent = text;
  if (className) node.className = className;
  return node;
}

function button(label, action, className) {
  const result = el('button', label, className);
  result.type = 'button';
  result.addEventListener('click', () => Promise.resolve().then(action).catch(error => notify(error.message, true)));
  return result;
}

function notify(message, error = false) {
  notice.textContent = message;
  notice.classList.toggle('error', error);
  notice.hidden = false;
  clearTimeout(messageTimer);
  messageTimer = setTimeout(() => { notice.hidden = true; }, 6000);
}

function field(name, label, options = {}) {
  const { type = 'text', value, choices, required = false, ...attributes } = options;
  const wrapper = el('label', label, type === 'checkbox' ? 'check' : '');
  const input = el(choices ? 'select' : 'input');
  input.name = name;
  input.required = required;
  if (choices) {
    for (const [key, title] of choices) {
      const option = el('option', title);
      option.value = key;
      input.append(option);
    }
  } else {
    input.type = type;
  }
  for (const [key, content] of Object.entries(attributes)) input[key] = content;
  if (type === 'checkbox') input.checked = Boolean(value);
  else if (value !== undefined && value !== null) input.value = value;
  wrapper.append(input);
  return wrapper;
}

function equipmentField(amenities, selectedIds = []) {
  const wrapper = el('div', null, 'equipment-field');
  wrapper.append(el('span', 'Оборудование', 'field-title'));
  const picker = el('details', null, 'equipment-picker');
  const summary = el('summary');
  const panel = el('div', null, 'equipment-options');
  const group = el('fieldset');
  group.append(el('legend', 'Выберите оборудование'));
  const inputs = [];
  function updateSummary() {
    const count = inputs.filter(input => input.checked).length;
    summary.textContent = count ? 'Выбрано: ' + count : 'Выбрать оборудование';
  }
  for (const amenity of amenities) {
    const label = el('label', null, 'check');
    const input = el('input');
    input.type = 'checkbox';
    input.name = 'amenityIds';
    input.value = amenity.id;
    input.checked = selectedIds.includes(amenity.id);
    input.addEventListener('change', updateSummary);
    inputs.push(input);
    label.append(input, el('span', amenity.name));
    group.append(label);
  }
  function selectAll(checked) {
    for (const input of inputs) input.checked = checked;
    updateSummary();
  }
  panel.append(group, actions(
    button('Выбрать всё', () => selectAll(true), 'quiet'),
    button('Снять всё', () => selectAll(false), 'quiet'),
    button('Готово', () => {
      picker.open = false;
      summary.focus();
    })
  ));
  picker.append(summary, panel);
  wrapper.append(picker);
  updateSummary();
  return wrapper;
}

function form(fields, label, action, className = '') {
  const result = el('form', null, className);
  const submit = el('button', label);
  const error = el('p', '', 'form-error');
  error.setAttribute('role', 'alert');
  const actions = el('div', null, 'actions');
  actions.append(submit, error);
  result.append(...fields, actions);
  result.addEventListener('submit', async event => {
    event.preventDefault();
    error.textContent = '';
    submit.disabled = true;
    try {
      await action(new FormData(result), result);
    } catch (problem) {
      error.textContent = problem.message;
    } finally {
      submit.disabled = false;
    }
  });
  return result;
}

function table(headings, rows, empty = 'Нет записей') {
  if (!rows.length) return el('p', empty, 'empty');
  const wrap = el('div', null, 'table-wrap');
  const table = el('table');
  const header = el('tr');
  for (const name of headings) {
    const th = el('th', name);
    th.scope = 'col';
    header.append(th);
  }
  const thead = el('thead');
  thead.append(header);
  const tbody = el('tbody');
  for (const cells of rows) {
    const row = el('tr');
    for (const value of cells) {
      const cell = el('td');
      if (value instanceof Node) cell.append(value);
      else cell.textContent = value ?? '—';
      row.append(cell);
    }
    tbody.append(row);
  }
  table.append(thead, tbody);
  wrap.append(table);
  return wrap;
}

function actions(...items) {
  const wrapper = el('div', null, 'actions');
  wrapper.append(...items);
  return wrapper;
}

function showDialog(title, content) {
  dialogTitle.textContent = title;
  dialogBody.replaceChildren(content);
  if (!dialog.open) dialog.showModal();
}

function heading(title, copy, action) {
  const head = el('div', null, 'section-head');
  head.append(el('h1', title));
  if (action) head.append(action);
  main.append(head);
  if (copy) main.append(el('p', copy, 'subtitle'));
}

function query(data) {
  const params = new URLSearchParams();
  for (const [key, value] of data) if (value !== '') params.append(key, value);
  return params;
}

function choice(items, label = 'Все') {
  return [['', label], ...Object.entries(items)];
}

function currentRole() { return user?.roles[0]; }

async function refs() {
  if (!references) references = await api('/catalog');
  return references;
}

async function refreshNotifications() {
  const panel = document.querySelector('#notifications');
  const accountId = user?.id;
  panel.hidden = true;
  panel.replaceChildren();
  if (currentRole() !== 'CLIENT') return;
  const items = await api('/notifications');
  if (user?.id !== accountId || currentRole() !== 'CLIENT') return;
  for (const item of items) {
    const card = el('article', null, 'notification-card');
    const text = el('div');
    text.append(el('h3', 'Информация по вашей заявке обновлена'),
      el('p', 'Бронь №' + item.bookingId + ' · ' + item.workspace + '. ' +
        (decisions[item.decision] || 'Решение принято') + '. Удержание: ' + currency.format(item.penaltyAmount)));
    card.append(text, button('Посмотреть', async () => {
      await bookingDetails(item.bookingId, false);
      await api('/notifications/' + item.id + '/read', { method: 'PATCH' });
      await refreshNotifications();
    }, 'quiet'));
    panel.append(card);
  }
  panel.hidden = items.length === 0;
}

async function go(view) {
  const id = ++navigationVersion;
  currentView = view;
  main.replaceChildren(el('p', 'Загрузка…'));
  renderNavigation();
  try {
    const render = await view();
    if (id === navigationVersion) {
      main.replaceChildren();
      render();
      void refreshNotifications().catch(error => notify(error.message, true));
    }
  } catch (error) {
    if (id === navigationVersion) {
      main.replaceChildren(el('p', error.message, 'empty'), button('Повторить', () => go(view), 'quiet'));
    }
  }
}

function renderNavigation() {
  navigation.replaceChildren();
  account.replaceChildren();
  if (!user) {
    account.append(button('Войти', () => authForm(false), 'quiet'));
    return;
  }
  const pages = [['Каталог', catalog], ['Справочники', reference], ['Профиль', profile]];
  if (currentRole() === 'CLIENT') pages.splice(2, 0, ['Мои брони', bookings]);
  if (currentRole() === 'MANAGER') pages.splice(2, 0, ['Брони', bookings], ['Статистика', statistics]);
  if (currentRole() === 'ADMIN') pages.splice(2, 0, ['Пользователи', users], ['Журнал', audit], ['Статистика', statistics]);
  for (const [label, view] of pages) {
    const tab = button(label, () => go(view));
    if (currentView === view) tab.setAttribute('aria-current', 'page');
    navigation.append(tab);
  }
  const about = el('a', 'Об авторе', 'button quiet');
  about.href = '/about.html';
  navigation.append(about);
  account.append(el('span', roles[currentRole()]), button('Выйти', logout, 'quiet'));
}

function logout() {
  session.logout();
  user = null;
  references = null;
  if (dialog.open) dialog.close();
  return go(home);
}

async function home() {
  return () => {
    const intro = el('section', null, 'intro');
    intro.append(el('h1', 'Место для работы и встреч'),
      el('p', 'В «Точке работы» можно подобрать стол, переговорную или кабинет, проверить занятость и забронировать время.'),
      actions(button('Войти', () => authForm(false)), button('Зарегистрироваться', () => authForm(true), 'quiet')));
    main.append(intro);
  };
}

function authForm(register) {
  const fields = [field('email', 'Email', { type: 'email', required: true, maxLength: 254, autocomplete: 'username' }),
    field('password', 'Пароль', { type: 'password', required: true, minLength: register ? 8 : 1,
      maxLength: 72, autocomplete: register ? 'new-password' : 'current-password' })];
  if (register) fields.unshift(field('fullName', 'ФИО', { required: true, maxLength: 150, autocomplete: 'name' }),
    field('phone', 'Телефон', { type: 'tel', pattern: '\\+?[0-9]{7,15}', autocomplete: 'tel' }));
  showDialog(register ? 'Регистрация' : 'Вход', form(fields, register ? 'Создать аккаунт' : 'Войти', async values => {
    const body = Object.fromEntries(values);
    if (register) {
      body.phone ||= null;
      await api('/auth/register', { method: 'POST', body });
    }
    const result = await api('/auth/login', { method: 'POST', body: { email: body.email, password: body.password } });
    session.login(result.token);
    user = await api('/me');
    dialog.close();
    await go(catalog);
  }));
}

async function catalog() {
  const data = await refs();
  const first = await api('/workspaces');
  return () => {
    const manager = currentRole() === 'MANAGER';
    heading('Каталог мест', 'Рабочие столы, переговорные и кабинеты. Время указано для ' + data.timeZone + '.',
      manager ? button('Добавить место', () => workspaceForm()) : null);
    const results = el('section');
    const filter = form([
      field('q', 'Название, код или описание'),
      field('zoneId', 'Зона', { choices: [['', 'Все зоны'], ...data.zones.map(zone => [zone.id, zone.name])] }),
      field('type', 'Вид места', { choices: choice(types) }),
      field('capacity', 'Вместимость от', { type: 'number', min: 1 }),
      field('maxPrice', 'Цена до, ₽/ч', { type: 'number', min: 0, step: '.01' }),
      equipmentField(data.amenities),
      field('freeFrom', 'Свободно с', { type: 'datetime-local', step: 1800 }),
      field('freeTo', 'Свободно до', { type: 'datetime-local', step: 1800 }),
      field('sort', 'Сортировка', { choices: [['name', 'Название'], ['pricePerHour', 'Цена'], ['capacity', 'Вместимость'], ['zone', 'Зона'], ['code', 'Код']] }),
      field('descending', 'По убыванию', { type: 'checkbox' })
    ], 'Найти', values => load(0, values), 'filters panel');
    async function load(page, values) {
      const params = query(values);
      if (params.get('descending')) params.set('descending', 'true');
      params.set('page', page);
      display(await api('/workspaces?' + params), page, values);
    }
    function display(list, page, values) {
      results.replaceChildren(table(['Фото', 'Код', 'Место', 'Зона', 'Вид', 'Вместимость', 'Цена за час', 'Доступность', ''],
        list.workspaces.map(item => [workspacePhoto(item.code, 'workspace-thumb') ?? '—', item.code, item.name, item.zone, types[item.type], item.capacity, currency.format(item.pricePerHour),
          item.active ? 'Активно' : 'Скрыто', button('Подробнее', () => workspaceDetails(item.id), 'quiet')]),
        'Места по заданным условиям не найдены'));
      if (list.pages > 1) {
        const previous = button('Назад', () => load(page - 1, values), 'quiet');
        previous.disabled = page === 0;
        const next = button('Вперёд', () => load(page + 1, values), 'quiet');
        next.disabled = page === list.pages - 1;
        const pager = el('div', null, 'pagination');
        pager.append(previous, el('span', `Страница ${page + 1} из ${list.pages} · мест: ${list.count}`), next);
        results.append(pager);
      }
    }
    display(first, 0, new FormData(filter));
    main.append(filter, results);
  };
}

async function workspaceDetails(id) {
  const item = await api('/workspaces/' + id);
  const body = el('div');
  const photo = workspacePhoto(item.code, 'workspace-photo');
  if (photo) body.append(photo);
  body.append(el('p', item.description), details([
    ['Код и вид', item.code + ' · ' + types[item.type]], ['Зона', item.zone.name],
    ['Часы работы', item.zone.openTime.slice(0, 5) + '–' + item.zone.closeTime.slice(0, 5)],
    ['Вместимость', item.capacity], ['Цена за час', currency.format(item.pricePerHour)],
    ['Оборудование', item.amenities.map(amenity => amenity.name).join(', ') || 'Нет']
  ]));
  const result = el('div');
  body.append(form([field('date', 'Дата для просмотра занятости', { type: 'date', required: true })], 'Проверить занятость', async values => {
    const intervals = await api(`/workspaces/${id}/availability?date=` + values.get('date'));
    const data = await refs();
    const closed = data.holidays.some(item => item.date === values.get('date'));
    result.replaceChildren(el('p', closed ? 'Коворкинг закрыт в этот день' : intervals.length
      ? 'Занято: ' + intervals.map(slot => slot.start.slice(11, 16) + '–' + slot.end.slice(11, 16)).join(', ')
      : 'Занятых интервалов нет'));
  }), result);
  const commands = actions();
  if (currentRole() === 'CLIENT' && item.active) commands.append(button('Забронировать', () => bookingForm(item)));
  if (currentRole() === 'MANAGER') {
    if (item.active) commands.append(button('Бронь за клиента', () => bookingForm(item, null, true)));
    commands.append(button('Изменить', () => workspaceForm(item), 'quiet'),
      button('Удалить', () => confirmAction('Удалить место «' + item.name + '»?', async () => {
        await api('/workspaces/' + item.id, { method: 'DELETE' });
        await go(catalog);
      }), 'danger'));
  }
  body.append(commands);
  showDialog(item.name, body);
}

function details(entries) {
  const list = el('dl');
  for (const [name, value] of entries) list.append(el('dt', name), el('dd', value ?? '—'));
  return list;
}

async function workspaceForm(item) {
  const data = await refs();
  const fields = [
    field('zoneId', 'Зона', { choices: data.zones.map(zone => [zone.id, zone.name]), value: item?.zone.id, required: true }),
    field('code', 'Код', { value: item?.code, required: true, maxLength: 30 }),
    field('name', 'Название', { value: item?.name, required: true, maxLength: 120 }),
    field('type', 'Вид места', { choices: Object.entries(types), value: item?.type, required: true }),
    field('capacity', 'Вместимость', { type: 'number', min: 1, max: 32767, value: item?.capacity ?? 1, required: true }),
    field('pricePerHour', 'Цена за час, ₽', { type: 'number', min: 0, step: '.01', value: item?.pricePerHour, required: true }),
    field('description', 'Описание', { value: item?.description, maxLength: 500 }),
    equipmentField(data.amenities, item?.amenities.map(amenity => amenity.id) ?? []),
    field('active', 'Активно', { type: 'checkbox', value: item?.active ?? true })
  ];
  showDialog(item ? 'Изменить место' : 'Добавить место', form(fields, 'Сохранить', async values => {
    const body = Object.fromEntries(values);
    body.zoneId = Number(body.zoneId);
    body.capacity = Number(body.capacity);
    body.pricePerHour = Number(body.pricePerHour);
    body.amenityIds = values.getAll('amenityIds').map(Number);
    body.active = values.has('active');
    await api('/workspaces/' + (item?.id ?? 'save'), { method: item ? 'PUT' : 'POST', body });
    dialog.close();
    await go(catalog);
    notify('Место сохранено');
  }));
}

function bookingForm(item, booking, forClient = false) {
  const fields = [
    field('start', 'Начало', { type: 'datetime-local', step: 1800, required: true, value: booking?.start }),
    field('end', 'Окончание', { type: 'datetime-local', step: 1800, required: true, value: booking?.end }),
    field('guestsCount', 'Число гостей', { type: 'number', min: 1, max: item.capacity,
      value: booking?.guestsCount ?? 1, required: true })
  ];
  if (forClient) fields.unshift(field('clientId', 'ID клиента', { type: 'number', min: 1, required: true }));
  const description = el('p', `Час стоит ${currency.format(item.pricePerHour)} до скидки. Выберите интервал от 1 до 12 часов в пределах одного дня.`);
  const body = el('div');
  body.append(description, form(fields, 'Сохранить бронь', async values => {
    const request = { workspaceId: item.id, start: values.get('start'), end: values.get('end'),
      guestsCount: Number(values.get('guestsCount')) };
    const path = booking ? '/' + booking.id : forClient ? '/for-client' : '';
    const data = booking ? { version: booking.version, booking: request }
      : forClient ? { clientId: Number(values.get('clientId')), booking: request } : request;
    const saved = await api('/bookings' + path, { method: booking ? 'PUT' : 'POST', body: data });
    dialog.close();
    await go(bookings);
    notify('Бронь сохранена. Стоимость ' + currency.format(saved.totalPrice));
  }));
  showDialog((booking ? 'Перенести бронь' : 'Забронировать') + ' · ' + item.name, body);
}

function localTime(time) {
  return time.slice(0, 10).split('-').reverse().join('.') + ', ' + time.slice(11, 16);
}

async function bookings() {
  const manager = currentRole() === 'MANAGER';
  const base = manager ? '/bookings' : '/bookings/my';
  const data = await api(base);
  return () => {
    heading(manager ? 'Бронирования' : 'Мои брони', 'Все интервалы показаны по времени коворкинга.');
    const results = el('section');
    const filters = [
      field('status', 'Статус', { choices: choice(statuses) }),
      field('from', 'Период с', { type: 'date' }), field('to', 'Период по', { type: 'date' }),
      field('workspaceId', 'ID места', { type: 'number', min: 1 }),
      field('sort', 'Сортировка', { choices: [['start', 'Начало'], ['created', 'Дата создания'], ['price', 'Стоимость']] })
    ];
    if (manager) filters.splice(4, 0, field('clientId', 'ID клиента', { type: 'number', min: 1 }));
    const filter = form(filters, 'Найти', async values => display(await api(base + '?' + query(values))), 'panel filters');
    function display(bookings) {
      const labels = ['Место', 'Интервал', 'Гостей', 'Статус', 'Стоимость', 'Удержание', ''];
      if (manager) labels.splice(1, 0, 'Клиент');
      results.replaceChildren(table(labels, bookings.map(item => {
        const cells = [item.workspace, localTime(item.start) + '–' + item.end.slice(11, 16), item.guestsCount,
          statuses[item.status], currency.format(item.totalPrice), currency.format(item.penaltyAmount),
          button('Подробнее', () => bookingDetails(item.id, manager), 'quiet')];
        if (manager) cells.splice(1, 0, item.client);
        return cells;
      }), 'Бронирования не найдены'));
    }
    display(data);
    main.append(filter, results);
  };
}

async function bookingDetails(id, manager) {
  const booking = await api('/bookings/' + id);
  const body = el('div');
  body.append(details([
    ['Место', booking.workspace], ['Клиент', booking.client],
    ['Интервал', localTime(booking.start) + '–' + booking.end.slice(11, 16)], ['Статус', statuses[booking.status]],
    ['Стоимость', currency.format(booking.totalPrice)], ['Скидка', booking.discountPercent + ' %'],
    ['Удержание', currency.format(booking.penaltyAmount)], ['Причина отмены', booking.reason],
    ['Причина заявки', booking.requestReason], ['Решение по заявке', decisions[booking.requestDecision]]
  ]));
  const buttons = actions();
  function add(label, command, reasonRequired = false, style = 'quiet') {
    buttons.append(button(label, () => {
      if (reasonRequired) {
        showDialog(label, form([field('reason', 'Причина', { required: true, maxLength: 255 })], label,
          values => submit(command, values.get('reason'))));
      } else {
        confirmAction(label + '?', () => submit(command));
      }
    }, style));
  }
  async function submit(command, reason) {
    await api(`/bookings/${id}/status`, { method: 'PATCH', body: { command, reason, version: booking.version } });
    if (dialog.open) dialog.close();
    await go(bookings);
    notify('Бронь обновлена');
  }
  if (manager && booking.status === 'NEW') add('Подтвердить', 'CONFIRM');
  if (manager && booking.status === 'CONFIRMED') add('Завершить', 'COMPLETE');
  if (manager && ['NEW', 'CONFIRMED'].includes(booking.status)) add('Отменить бронь', 'CANCEL', true, 'danger');
  if (manager && booking.status === 'CANCEL_REQUESTED') {
    add('Одобрить без удержания', 'APPROVE_FREE');
    add('Одобрить с удержанием', 'APPROVE_WITH_PENALTY');
    add('Отклонить заявку', 'REJECT_REQUEST');
  }
  if (!manager && booking.status === 'NEW') {
    buttons.append(button('Перенести', async () => bookingForm(await api('/workspaces/' + booking.workspaceId), booking), 'quiet'));
    add('Отменить бронь', 'CANCEL', false, 'danger');
  }
  if (!manager && ['NEW', 'CONFIRMED'].includes(booking.status)) add('Запросить отмену', 'REQUEST_CANCEL', true);
  body.append(buttons);
  showDialog('Бронь №' + id, body);
}

function confirmAction(message, action) {
  const body = el('div');
  const error = el('p', '', 'form-error');
  error.setAttribute('role', 'alert');
  const confirm = button('Подтвердить', async () => {
    confirm.disabled = true;
    try {
      await action();
      dialog.close();
    } catch (problem) {
      error.textContent = problem.message;
    } finally {
      confirm.disabled = false;
    }
  }, 'danger');
  body.append(el('p', message), error, actions(confirm, button('Назад', () => dialog.close(), 'quiet')));
  showDialog('Подтверждение', body);
}

async function reference() {
  const data = await refs();
  return () => {
    heading('Справочники', 'Часы работы, оборудование, тарифы и нерабочие дни.');
    const sections = [
      ['Зоны', ['Зона', 'Этаж', 'Часы работы', 'Описание'], data.zones.map(zone => [zone.name, zone.floor,
        zone.openTime.slice(0, 5) + '–' + zone.closeTime.slice(0, 5), zone.description])],
      ['Оборудование', ['Название', 'Описание'], data.amenities.map(item => [item.name, item.description])],
      ['Тарифы', ['Название', 'Скидка', 'Условия'], data.tariffs.map(item => [item.name, item.discountPercent + ' %', item.description])],
      ['Нерабочие дни', ['Дата', 'Название'], data.holidays.map(item => [item.date, item.name])]
    ];
    for (const [title, headers, rows] of sections) {
      const section = el('section', null, 'panel form-stack');
      section.append(el('h2', title), table(headers, rows));
      if (title === 'Тарифы' && currentRole() === 'MANAGER') section.append(button('Назначить тариф', () => tariffForm(data.tariffs)));
      main.append(section);
    }
  };
}

function tariffForm(tariffs) {
  showDialog('Назначить тариф', form([
    field('clientId', 'ID клиента', { type: 'number', min: 1, required: true }),
    field('tariffId', 'Тариф', { choices: tariffs.map(tariff => [tariff.id, tariff.name]), required: true }),
    field('until', 'Действует по', { type: 'date' })
  ], 'Назначить', async values => {
    await api('/users/' + values.get('clientId') + '/tariff', { method: 'PATCH',
      body: { tariffId: Number(values.get('tariffId')), until: values.get('until') || null } });
    dialog.close();
    notify('Тариф назначен');
  }));
}

async function profile() {
  const item = await api('/me');
  const data = await refs();
  return () => {
    heading('Профиль');
    const panel = el('section', null, 'panel about');
    const expired = item.tariffUntil && item.tariffUntil < new Intl.DateTimeFormat('sv-SE', { timeZone: data.timeZone }).format(new Date());
    const tariff = !expired && data.tariffs.find(tariff => tariff.id === item.tariffId);
    panel.append(details([['ID', item.id], ['Email', item.email], ['Роль', roles[item.roles[0]]],
      ...(item.roles.includes('CLIENT') ? [['Тариф', tariff?.name || 'Базовый'], ['Действует по', tariff ? item.tariffUntil || 'Бессрочно' : '—']] : [])]));
    panel.append(form([
      field('fullName', 'ФИО', { value: item.fullName, required: true, maxLength: 150 }),
      field('phone', 'Телефон', { type: 'tel', value: item.phone, pattern: '\\+?[0-9]{7,15}' }),
      field('password', 'Новый пароль', { type: 'password', minLength: 8, maxLength: 72, autocomplete: 'new-password' })
    ], 'Сохранить', async values => {
      user = await api('/me', { method: 'PUT', body: { fullName: values.get('fullName'),
        phone: values.get('phone') || null, password: values.get('password') || null } });
      await go(profile);
      notify('Профиль сохранён');
    }, 'form-stack'));
    main.append(panel);
  };
}

async function users() {
  const first = await api('/users');
  return () => {
    heading('Пользователи', 'Создание учётных записей, управление ролями и блокировками.',
      button('Добавить пользователя', userForm));
    const results = el('section');
    const filters = form([
      field('q', 'Имя или email'), field('role', 'Роль', { choices: choice(roles) }),
      field('blocked', 'Доступ', { choices: [['', 'Все'], ['false', 'Активные'], ['true', 'Заблокированные']] }),
      field('newestFirst', 'Сортировка', { choices: [['false', 'По имени'], ['true', 'Сначала новые']] })
    ], 'Найти', async values => display(await api('/users?' + query(values))), 'panel filters');
    function display(data) {
      results.replaceChildren(table(['ID', 'ФИО', 'Email', 'Роль', 'Доступ', ''],
        data.users.map(item => [item.id, item.fullName, item.email, roles[item.roles[0]],
          item.blocked ? 'Заблокирован' : 'Активен',
          item.id === user.id ? 'Ваш профиль' : actions(button('Изменить', () => userAccessForm(item), 'quiet'),
            button('Удалить', () => confirmAction('Удалить учётную запись «' + item.fullName + '»?', async () => {
              await api('/users/' + item.id, { method: 'DELETE' });
              await go(users);
            }), 'danger'))]), 'Пользователи не найдены'));
    }
    display(first);
    main.append(filters, results);
  };
}

function userForm() {
  showDialog('Добавить пользователя', form([
    field('fullName', 'ФИО', { required: true, maxLength: 150 }),
    field('email', 'Email', { type: 'email', required: true, maxLength: 254 }),
    field('password', 'Пароль', { type: 'password', required: true, minLength: 8, maxLength: 72 }),
    field('role', 'Роль', { choices: Object.entries(roles), required: true })
  ], 'Добавить', async values => {
    const { role, ...account } = Object.fromEntries(values);
    await api('/users/save', { method: 'POST', body: { role, account } });
    dialog.close();
    await go(users);
    notify('Пользователь создан');
  }));
}

function userAccessForm(item) {
  showDialog('Доступ · ' + item.fullName, form([
    field('role', 'Роль', { choices: Object.entries(roles), value: item.roles[0], required: true }),
    field('blocked', 'Заблокирован', { type: 'checkbox', value: item.blocked })
  ], 'Сохранить', async values => {
    await api('/users/' + item.id, { method: 'PUT', body: { role: values.get('role'), blocked: values.has('blocked') } });
    dialog.close();
    await go(users);
    notify('Доступ обновлён');
  }));
}

async function audit() {
  const entries = await api('/audit');
  return () => {
    heading('Журнал действий', 'Последние 100 действий с пользователями, местами и бронями.');
    const labels = {
      USER_CREATED: 'Создан пользователь', USER_ACCESS_CHANGED: 'Изменён доступ', USER_DELETED: 'Удалён пользователь',
      WORKSPACE_CREATED: 'Создано место', WORKSPACE_UPDATED: 'Изменено место', WORKSPACE_DELETED: 'Удалено место',
      TARIFF_ASSIGNED: 'Назначен тариф', BOOKING_CREATED: 'Создана бронь', BOOKING_MOVED: 'Бронь перенесена',
      BOOKING_CONFIRM: 'Бронь подтверждена', BOOKING_COMPLETE: 'Бронь завершена', BOOKING_COMPLETED: 'Бронь завершена',
      BOOKING_CANCEL: 'Бронь отменена', BOOKING_CANCELLED: 'Бронь отменена', BOOKING_EXPIRED: 'Истёк срок подтверждения',
      BOOKING_REQUEST_CANCEL: 'Запрошена отмена', BOOKING_REQUEST_EXPIRED: 'Истёк срок заявки',
      BOOKING_REJECT_REQUEST: 'Заявка отклонена', BOOKING_APPROVE_FREE: 'Одобрена отмена без удержания',
      BOOKING_APPROVE_WITH_PENALTY: 'Одобрена отмена с удержанием'
    };
    main.append(table(['Время', 'Действие', 'ID объекта', 'ID пользователя'], entries.map(item => [
      new Intl.DateTimeFormat('ru-RU', { timeZone: references?.timeZone || 'Europe/Moscow', dateStyle: 'short', timeStyle: 'short' }).format(new Date(item.createdAt)),
      labels[item.action] || item.action, item.entityId, item.actorId ?? 'Система'
    ])));
  };
}

async function statistics() {
  const first = await api('/stats');
  return () => {
    heading('Статистика');
    const result = el('section');
    main.append(form([
      field('from', 'С', { type: 'date', value: first.from, required: true }),
      field('to', 'По', { type: 'date', value: first.to, required: true })
    ], 'Показать', async values => display(await api('/stats?' + query(values))), 'filters panel'), result);
    function display(report) {
      result.replaceChildren();
      const total = Object.values(report.bookingsByStatus).reduce((sum, count) => sum + count, 0);
      const cards = el('div', null, 'grid');
      const average = report.averageMinutes >= 60
        ? `${Math.floor(report.averageMinutes / 60)} ч ${report.averageMinutes % 60} мин`
        : report.averageMinutes + ' мин';
      for (const [label, value] of [['Бронирования', total], ['Средняя длительность', average],
        ['Удержания', currency.format(report.penalties)], ...(report.totalUsers === null ? [] : [['Пользователи', report.totalUsers]])]) {
        const card = el('div', null, 'panel');
        card.append(el('h3', label), el('p', value, 'number'));
        cards.append(card);
      }
      result.append(cards);
      const status = el('div', null, 'panel form-stack');
      status.append(el('h2', 'Брони по статусам'));
      status.append(table(['Статус', 'Число', 'Доля'], total ? Object.entries(report.bookingsByStatus).map(([key, count]) => {
        const bar = el('meter');
        bar.min = 0;
        bar.max = total;
        bar.value = count;
        bar.setAttribute('aria-label', statuses[key] + ': ' + count);
        return [statuses[key], count, bar];
      }) : [], 'Нет данных за период'));
      result.append(status);
      if (report.totalUsers !== null) {
        const distribution = el('div', null, 'panel form-stack');
        distribution.append(el('h2', 'Пользователи по ролям'), table(['Роль', 'Количество'],
          Object.entries(roles).map(([key, label]) => [label, report.usersByRole[key] || 0])));
        result.append(distribution);
      }
    }
    display(first);
  };
}

document.querySelector('#close-dialog').addEventListener('click', () => dialog.close());
window.addEventListener('session-ended', () => {
  if (user) {
    void logout();
    notify('Войдите снова, чтобы продолжить', true);
  }
});

async function start() {
  if (session.token()) {
    try {
      user = await api('/me');
    } catch (error) {
      notify(error.message, true);
    }
  }
  await go(user ? catalog : home);
}

void start();
