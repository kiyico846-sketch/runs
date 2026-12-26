import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const {
  isSafeHttpsUrl,
  escapeHtml,
  normalizeVersion,
  compareVersions,
  formatBytes,
  renderSafeMarkdown,
  normalizeGitHubReleases,
  normalizeUpdateJsonFallback,
  pickPrimaryRelease
} = require("./app.js");

describe("URL & XSS safety helpers", () => {
  it("accepts only valid HTTPS URLs with a domain", () => {
    assert.equal(isSafeHttpsUrl("https://github.com/kiyico846-sketch/runs/releases"), true);
    assert.equal(isSafeHttpsUrl("https://objects.githubusercontent.com/file.apk?token=1"), true);
    assert.equal(isSafeHttpsUrl("http://github.com/kiyico846-sketch/runs"), false);
    assert.equal(isSafeHttpsUrl("javascript:alert(1)"), false);
    assert.equal(isSafeHttpsUrl("https://github.com/bad path.apk"), false);
    assert.equal(isSafeHttpsUrl("https://localhost/runs.apk"), false);
    assert.equal(isSafeHttpsUrl(""), false);
    assert.equal(isSafeHttpsUrl(null), false);
  });

  it("escapes HTML entities in user/release text", () => {
    assert.equal(
      escapeHtml(`<script>alert("xss")</script> & 'test'`),
      "&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt; &amp; &#39;test&#39;"
    );
  });

  it("renders safe markdown while neutralizing XSS payloads", () => {
    const html = renderSafeMarkdown([
      "## Novidades",
      "- **Mascote** com `AURA_GLASS`",
      "- <img src=x onerror=alert(1)>",
      "<script>alert(1)</script>"
    ].join("\n"));

    assert.match(html, /<h4>Novidades<\/h4>/);
    assert.match(html, /<li><strong>Mascote<\/strong> com <code>AURA_GLASS<\/code><\/li>/);
    assert.doesNotMatch(html, /<script>/i);
    assert.doesNotMatch(html, /<img\s/i);
    assert.match(html, /&lt;img src=x onerror=alert\(1\)&gt;/);
    assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt;/);
  });
});

describe("Version parsing and formatting", () => {
  it("normalizes and compares semantic versions accurately", () => {
    assert.equal(normalizeVersion("v1.10.2"), "1.10.2");
    assert.equal(normalizeVersion("V2.0"), "2.0");
    assert.ok(compareVersions("v1.10.0", "v1.2.0") > 0);
    assert.ok(compareVersions("1.2.0", "1.2.1") < 0);
    assert.equal(compareVersions("v1.2.0", "1.2.0"), 0);
    assert.ok(compareVersions("2.0", "1.9.9") > 0);
  });

  it("formats byte sizes cleanly", () => {
    assert.equal(formatBytes(0), "—");
    assert.equal(formatBytes(-10), "—");
    assert.equal(formatBytes(12 * 1024 * 1024), "12.0 MB");
    assert.equal(formatBytes(15.36 * 1024 * 1024), "15.4 MB");
  });
});

describe("GitHub Releases normalization & selection", () => {
  it("filters drafts, picks safe APK assets, and sorts descending", () => {
    const releases = normalizeGitHubReleases([
      {
        id: 1,
        tag_name: "v1.2.0",
        name: "Runs 1.2",
        draft: false,
        prerelease: false,
        published_at: "2026-10-01T10:00:00Z",
        html_url: "https://github.com/kiyico846-sketch/runs/releases/tag/v1.2.0",
        body: "- Melhoria",
        assets: [
          {
            name: "runs-1.2.0.apk",
            content_type: "application/vnd.android.package-archive",
            browser_download_url: "https://github.com/kiyico846-sketch/runs/releases/download/v1.2.0/runs-1.2.0.apk",
            size: 14000000,
            download_count: 12
          }
        ]
      },
      {
        id: 2,
        tag_name: "v9.9.9",
        draft: true,
        prerelease: false,
        assets: []
      },
      {
        id: 3,
        tag_name: "v1.10.0-beta",
        name: "Runs 1.10 Beta",
        draft: false,
        prerelease: true,
        published_at: "2026-11-01T10:00:00Z",
        html_url: "javascript:alert(1)",
        body: "Beta notes",
        assets: [
          {
            name: "bad.apk",
            content_type: "application/vnd.android.package-archive",
            browser_download_url: "http://insecure.example.com/bad.apk",
            size: 123
          },
          {
            name: "runs-android",
            content_type: "application/vnd.android.package-archive",
            browser_download_url: "https://github.com/kiyico846-sketch/runs/releases/download/v1.10.0-beta/runs-android",
            size: 15000000,
            download_count: 3
          }
        ]
      }
    ]);

    assert.equal(releases.length, 2);
    assert.equal(releases[0].tagName, "v1.10.0-beta");
    assert.equal(releases[0].htmlUrl, "https://github.com/kiyico846-sketch/runs/releases");
    assert.equal(releases[0].apkAsset.name, "runs-android");
    assert.equal(releases[1].tagName, "v1.2.0");

    // Primary release should prefer latest stable release with APK over pre-release
    const primary = pickPrimaryRelease(releases);
    assert.equal(primary.tagName, "v1.2.0");
  });

  it("parses update.json fallback cleanly and rejects unsafe URLs", () => {
    const valid = normalizeUpdateJsonFallback({
      versionName: "1.4.0",
      downloadUrl: "https://github.com/kiyico846-sketch/runs/releases/download/v1.4.0/runs.apk",
      notes: "- Nova versão via update.json",
      sizeBytes: 18 * 1024 * 1024,
      publishedAt: "2026-12-01T00:00:00Z"
    });
    assert.equal(valid.length, 1);
    assert.equal(valid[0].versionLabel, "1.4.0");
    assert.equal(valid[0].apkAsset.name, "runs-v1.4.0.apk");

    const invalid = normalizeUpdateJsonFallback({
      versionName: "1.4.0",
      downloadUrl: "http://evil.example.com/runs.apk"
    });
    assert.equal(invalid.length, 0);
  });
});
