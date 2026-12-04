const GITHUB_API = "https://api.github.com/repos/unkn0wn-120911/APK-Cloner/releases/latest";
const PACKAGE_NAME = "com.unknown.apkcloner";

module.exports = async function update(request, response) {
  response.setHeader("Cache-Control", "public, s-maxage=300, stale-while-revalidate=600");

  if (request.method !== "GET") {
    response.setHeader("Allow", "GET");
    return response.status(405).json({ error: "Method not allowed." });
  }

  try {
    const releaseResponse = await fetch(GITHUB_API, {
      headers: {
        Accept: "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "APK-Cloner-Vercel-Update-API",
      },
      signal: AbortSignal.timeout(8000),
    });

    if (releaseResponse.status === 404) {
      return response.status(200).json({ latest: null });
    }
    if (!releaseResponse.ok) {
      throw new Error(`GitHub returned HTTP ${releaseResponse.status}.`);
    }

    const release = await releaseResponse.json();
    const version = /^v?(\d+)\.(\d+)\.(\d+)$/.exec(release.tag_name || "");
    const apk = release.assets?.find((asset) =>
      ["app-debug.apk", "apk-cloner-debug.apk"].includes(asset.name)
    );
    if (!version || !apk?.browser_download_url) {
      throw new Error("The latest release has no supported APK asset or semantic version tag.");
    }

    const versionCode =
      Number(version[1]) * 1_000_000 +
      Number(version[2]) * 1_000 +
      Number(version[3]);
    if (!Number.isSafeInteger(versionCode) || versionCode < 1 || versionCode > 2_100_000_000) {
      throw new Error("The release tag produces an invalid Android version code.");
    }

    return response.status(200).json({
      latest: {
        packageName: PACKAGE_NAME,
        versionCode,
        versionName: `${version[1]}.${version[2]}.${version[3]}`,
        tagName: release.tag_name,
        downloadUrl: apk.browser_download_url,
        sha256: typeof apk.digest === "string" ? apk.digest.replace(/^sha256:/, "") : null,
        releaseNotes: release.body || "",
        publishedAt: release.published_at || null,
      },
    });
  } catch (error) {
    console.error("Could not retrieve the latest APK Cloner release:", error);
    return response.status(502).json({ error: "The release service is temporarily unavailable." });
  }
};
