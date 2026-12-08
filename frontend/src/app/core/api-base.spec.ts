import { API_ON_RENDER, apiBase } from './api-base';

describe('where the API is', () => {
  it('on your computer, the same address as the page', () => {
    expect(apiBase('localhost')).toBe('');
    expect(apiBase('127.0.0.1')).toBe('');
  });

  it('on Render, its own address', () => {
    expect(apiBase('clinicdesk.onrender.com')).toBe(API_ON_RENDER);
    expect(API_ON_RENDER.startsWith('https://')).toBe(true);
  });
});
