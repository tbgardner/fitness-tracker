import { aboutPage } from './support/pages';

// Smoke test of the infra harness for PLAN-007 (PLAN-007/TASK-5, no case id): the page reader finds the text, links, buttons and
// pictures of web/about/about.html. It proves the support code reads the file; it asserts nothing of what the implementing tasks add.

describe('Infra harness: web/about/about.html reader', () => {
  const page = aboutPage();

  test('harness: the reader finds the title, the text, the links, the buttons and the pictures of the page', () => {
    expect(page.title).toBeTruthy();
    expect(page.headings.length).toBeGreaterThan(0);
    expect(page.text.length).toBeGreaterThan(0);
    expect(page.links.length).toBeGreaterThan(0);
    expect(page.links.every((link) => link.text.length > 0)).toBe(true);
    expect(page.pictures.length).toBeGreaterThan(0);
    expect(Array.isArray(page.buttons)).toBe(true);
    expect(Array.isArray(page.scripts)).toBe(true);
  });

  test('harness: the reader sees a link to the privacy notice and no markup in the text', () => {
    expect(page.links.map((link) => link.href)).toContain('/privacy');
    expect(page.text).not.toMatch(/[<>]/);
    expect(page.text).not.toContain('<!--');
  });
});
