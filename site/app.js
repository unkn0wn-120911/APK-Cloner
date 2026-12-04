const RELEASES_URL =
  "https://api.github.com/repos/unkn0wn-120911/APK-Cloner/releases?per_page=10";
const DOWNLOAD_NAMES = new Set(["app-debug.apk", "apk-cloner-debug.apk"]);
const SITE_APK = "downloads/apk-cloner-debug.apk";
const SITE_BUILD_INFO = "downloads/build-info.json";

const releaseTitle = document.querySelector("#release-title");
const releaseMeta = document.querySelector("#release-meta");
const downloadButton = document.querySelector("#download-button");
const downloadSize = document.querySelector("#download-size");
const releaseDate = document.querySelector("#release-date");
const releaseNotice = document.querySelector("#release-notice");
const releaseLink = document.querySelector("#release-link");

document.querySelector("#current-year").textContent = String(new Date().getFullYear());

const menuToggle = document.querySelector(".menu-toggle");
const navigation = document.querySelector("#primary-nav");
menuToggle.addEventListener("click", () => {
  const isExpanded = menuToggle.getAttribute("aria-expanded") === "true";
  menuToggle.setAttribute("aria-expanded", String(!isExpanded));
  navigation.classList.toggle("is-open", !isExpanded);
});
navigation.addEventListener("click", (event) => {
  if (event.target.closest("a")) {
    menuToggle.setAttribute("aria-expanded", "false");
    navigation.classList.remove("is-open");
  }
});

function isTrustedAsset(url) {
  try {
    const parsed = new URL(url);
    return parsed.protocol === "https:" &&
      parsed.hostname === "github.com" &&
      parsed.pathname.startsWith("/unkn0wn-120911/APK-Cloner/releases/download/");
  } catch {
    return false;
  }
}

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return "APK download";
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function formatDate(value) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Release build";
  return new Intl.DateTimeFormat(undefined, {
    year: "numeric",
    month: "short",
    day: "numeric",
  }).format(date);
}

function setDownload(release, asset) {
  if (!isTrustedAsset(asset.browser_download_url)) {
    throw new Error("The release APK URL did not match the project.");
  }
  const version = release.tag_name || release.name || "Latest release";
  releaseTitle.textContent = version;
  releaseMeta.textContent = release.prerelease
    ? "Public prerelease · check notes before installing"
    : "Latest stable release";
  downloadButton.href = asset.browser_download_url;
  downloadButton.setAttribute("download", asset.name);
  downloadSize.textContent = formatBytes(asset.size);
  releaseDate.textContent = formatDate(release.published_at);
  releaseNotice.textContent = release.prerelease
    ? "This is a prerelease/debug build. It may not update an existing installation signed with another key. Review the release notes before installing."
    : "Check the release notes before installing. Android will show its normal install confirmation.";
  releaseLink.href = release.html_url;
}

function compareVersions(first, second) {
  const pattern = /^v?(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$/;
  const firstMatch = pattern.exec(first || "");
  const secondMatch = pattern.exec(second || "");
  if (!firstMatch || !secondMatch) return null;
  const firstParts = firstMatch.slice(1).map(Number);
  const secondParts = secondMatch.slice(1).map(Number);
  if (![...firstParts, ...secondParts].every(Number.isSafeInteger)) return null;
  for (let index = 0; index < firstParts.length; index += 1) {
    if (firstParts[index] !== secondParts[index]) {
      return firstParts[index] < secondParts[index] ? -1 : 1;
    }
  }
  return 0;
}

async function setCurrentSiteBuild() {
  const response = await fetch(SITE_BUILD_INFO, { cache: "no-store" });
  if (!response.ok) throw new Error("The current site build is unavailable.");
  const build = await response.json();
  if (!build.generated || !Number.isInteger(build.versionCode)) {
    throw new Error("The site has no generated APK metadata.");
  }
  releaseTitle.textContent = `Version ${build.versionName}`;
  releaseMeta.textContent = "Fresh debug build from the latest main branch";
  downloadButton.href = `${SITE_APK}?v=${encodeURIComponent(build.versionCode)}`;
  downloadButton.setAttribute("download", "apk-cloner-debug.apk");
  downloadSize.textContent = formatBytes(build.sizeBytes);
  releaseDate.textContent = `Built ${formatDate(build.builtAt)}`;
  releaseNotice.textContent =
    "This is a debug APK built from the latest main branch. Debug signing keys can differ between builds; Android may require uninstalling a previous version before installing this one.";
  releaseLink.href = "https://github.com/unkn0wn-120911/APK-Cloner/commits/main";
}

async function loadLatestApk() {
  let siteBuild;
  try {
    const response = await fetch(SITE_BUILD_INFO, { cache: "no-store" });
    if (response.ok) siteBuild = await response.json();
  } catch {
    siteBuild = undefined;
  }

  try {
    const response = await fetch(RELEASES_URL, {
      headers: { Accept: "application/vnd.github+json" },
      cache: "no-store",
    });
    if (!response.ok) throw new Error(`GitHub returned ${response.status}`);
    const releases = await response.json();
    const candidate = releases.find((release) =>
      !release.draft &&
      release.assets?.some((asset) => DOWNLOAD_NAMES.has(asset.name))
    );
    if (!candidate) throw new Error("No APK release asset found");
    const apk = candidate.assets.find((asset) => DOWNLOAD_NAMES.has(asset.name));
    const versionComparison = compareVersions(candidate.tag_name, siteBuild?.versionName);
    if (
      siteBuild?.generated &&
      (versionComparison === null || versionComparison < 0)
    ) {
      await setCurrentSiteBuild();
      return;
    }
    setDownload(candidate, apk);
  } catch {
    try {
      await setCurrentSiteBuild();
    } catch {
      releaseTitle.textContent = "Latest build";
      releaseMeta.textContent = "Browse the project releases on GitHub";
      downloadButton.href = "https://github.com/unkn0wn-120911/APK-Cloner/releases";
      downloadButton.removeAttribute("download");
      downloadSize.textContent = "View releases";
      releaseDate.textContent = "GitHub";
      releaseNotice.textContent =
        "The site build and release list are temporarily unavailable. Open GitHub Releases to check for a published APK.";
      releaseLink.href = "https://github.com/unkn0wn-120911/APK-Cloner/releases";
    }
  }
}

loadLatestApk();
