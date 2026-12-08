/**
 * Where the API is. On your computer, the page and the API share one address (ng serve passes /api on to :8080);
 * on Render they're two services, so the page calls the API's own address (allowed there by FRONTEND_ORIGIN).
 */
export const API_ON_RENDER = 'https://clinicdesk-api-eydv.onrender.com';

export function apiBase(hostname = location.hostname): string {
  return hostname === 'localhost' || hostname === '127.0.0.1' ? '' : API_ON_RENDER;
}
