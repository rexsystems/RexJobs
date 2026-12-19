const root = "rexjobs";

export const rexjobs = {
  label: "RexJobs",
  items: [
    { label: "Overview", slug: root },
    {
      label: "Getting started",
      items: [{ label: "Installation", slug: `${root}/getting-started/installation` }],
    },
    {
      label: "Configuration",
      items: [
        { label: "Settings", slug: `${root}/configuration/overview` },
        { label: "Writing jobs", slug: `${root}/configuration/jobs` },
      ],
    },
    {
      label: "Guides",
      items: [{ label: "Anti-exploit", slug: `${root}/guides/anti-exploit` }],
    },
    {
      label: "Reference",
      items: [
        { label: "Commands", slug: `${root}/reference/commands` },
        { label: "Permissions", slug: `${root}/reference/permissions` },
        { label: "Placeholders", slug: `${root}/reference/placeholders` },
        { label: "API", slug: `${root}/reference/api` },
      ],
    },
  ],
};
