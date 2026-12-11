const key = 'coworking-token';

export const session = {
  token: () => sessionStorage.getItem(key),
  login: token => sessionStorage.setItem(key, token),
  logout: () => sessionStorage.removeItem(key)
};

export async function api(path, { method = 'GET', body } = {}) {
  const headers = { Accept: 'application/json' };
  const token = session.token();
  if (token) headers.Authorization = 'Bearer ' + token;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch('/api/v1' + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new Error('Сервер недоступен. Проверьте подключение и повторите запрос');
  }
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (response.status === 401 && !path.startsWith('/auth/')) {
    session.logout();
    window.dispatchEvent(new Event('session-ended'));
  }
  if (!response.ok) throw new Error(data.message || `Ошибка запроса (${response.status})`);
  return data;
}
