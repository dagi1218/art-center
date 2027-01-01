"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import {
  BadgeCheck,
  Building2,
  ChevronLeft,
  ChevronRight,
  MapPin,
  Palette,
  Search,
  SlidersHorizontal,
  UserRound,
  X,
} from "lucide-react";
import { ApiClientError, apiFetch } from "@/lib/api/client";
import type {
  DiscoverySearchContentType,
  DiscoverySearchItem,
  DiscoverySearchPageResponse,
  DiscoverySearchSort,
} from "@/types/api";

type TypeFilter = "ALL" | DiscoverySearchContentType;

const AVAILABILITY_OPTIONS = ["Available", "In auction", "Reserved", "Sold", "Exhibited"];
const INSTITUTION_OPTIONS = [
  "GALLERY",
  "MUSEUM",
  "ART_SPACE",
  "FOUNDATION",
  "CULTURAL_CENTER",
];

function formatEtb(value: number): string {
  return `ETB ${new Intl.NumberFormat("en-US", { maximumFractionDigits: 0 }).format(value)}`;
}

function itemHref(item: DiscoverySearchItem): string {
  if (item.contentType === "ARTWORK") {
    return `/artworks/${encodeURIComponent(item.id)}`;
  }
  if (item.contentType === "ARTIST") {
    return `/artists/${encodeURIComponent(item.id)}`;
  }
  return `/explore?type=INSTITUTION&q=${encodeURIComponent(item.title)}`;
}

export function ExploreWorkspace({
  initialQuery = "",
  initialType = "ALL",
}: {
  initialQuery?: string;
  initialType?: TypeFilter;
}) {
  const [queryInput, setQueryInput] = useState(initialQuery);
  const [appliedQuery, setAppliedQuery] = useState(initialQuery);
  const [type, setType] = useState<TypeFilter>(initialType);
  const [sort, setSort] = useState<DiscoverySearchSort>("RELEVANCE");
  const [showFilters, setShowFilters] = useState(false);

  const [medium, setMedium] = useState("");
  const [category, setCategory] = useState("");
  const [availability, setAvailability] = useState("");
  const [minPriceEtb, setMinPriceEtb] = useState("");
  const [maxPriceEtb, setMaxPriceEtb] = useState("");
  const [location, setLocation] = useState("");
  const [institutionType, setInstitutionType] = useState("");

  const [page, setPage] = useState(0);
  const [results, setResults] = useState<DiscoverySearchPageResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const effectiveSort: DiscoverySearchSort =
    (sort === "PRICE_ASC" || sort === "PRICE_DESC") && type !== "ARTWORK"
      ? "RELEVANCE"
      : sort === "CATEGORY_ASC" && type !== "ARTWORK" && type !== "INSTITUTION"
        ? "RELEVANCE"
        : sort;

  useEffect(() => {
    let active = true;
    const params = new URLSearchParams();
    if (appliedQuery.trim()) params.set("q", appliedQuery.trim());
    params.set("type", type);
    params.set("sort", effectiveSort);
    params.set("page", String(page));
    params.set("size", "12");
    if (medium.trim()) params.set("medium", medium.trim());
    if (category.trim()) params.set("category", category.trim());
    if (availability) params.set("availability", availability);
    if (minPriceEtb.trim()) params.set("minPriceEtb", minPriceEtb.trim());
    if (maxPriceEtb.trim()) params.set("maxPriceEtb", maxPriceEtb.trim());
    if (location.trim()) params.set("location", location.trim());
    if (institutionType) params.set("institutionType", institutionType);

    apiFetch<DiscoverySearchPageResponse>(`/api/v1/discovery/search?${params.toString()}`)
      .then((data) => {
        if (!active) return;
        setResults(data);
        setErrorMessage(null);
      })
      .catch((err: unknown) => {
        if (!active) return;
        setErrorMessage(
          err instanceof ApiClientError ? err.message : "Unable to load discovery results right now."
        );
      })
      .finally(() => {
        if (active) setIsLoading(false);
      });

    return () => {
      active = false;
    };
  }, [
    appliedQuery,
    availability,
    category,
    effectiveSort,
    institutionType,
    location,
    maxPriceEtb,
    medium,
    minPriceEtb,
    page,
    type,
  ]);

  function handleSearchSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setIsLoading(true);
    setPage(0);
    setAppliedQuery(queryInput);
  }

  function handleTypeChange(nextType: TypeFilter) {
    setIsLoading(true);
    setType(nextType);
    setPage(0);
    if ((sort === "PRICE_ASC" || sort === "PRICE_DESC") && nextType !== "ARTWORK") {
      setSort("RELEVANCE");
    } else if (sort === "CATEGORY_ASC" && nextType !== "ARTWORK" && nextType !== "INSTITUTION") {
      setSort("RELEVANCE");
    }
  }

  function handleResetFilters() {
    setIsLoading(true);
    setMedium("");
    setCategory("");
    setAvailability("");
    setMinPriceEtb("");
    setMaxPriceEtb("");
    setLocation("");
    setInstitutionType("");
    setSort("RELEVANCE");
    setPage(0);
  }

  const hasActiveFilters = Boolean(
    medium || category || availability || minPriceEtb || maxPriceEtb || location || institutionType
  );

  return (
    <main className="pt-[110px] pb-24 mx-auto max-w-[1440px] px-5 md:px-10 min-h-[75vh] space-y-8">
      <section className="space-y-4">
        <p className="label text-accent">Discovery</p>
        <div className="flex flex-wrap items-end justify-between gap-6">
          <div className="max-w-3xl">
            <h1 className="font-display text-5xl md:text-7xl tracking-tight leading-[0.98]">
              Explore ArtCenter
            </h1>
            <p className="mt-3 opacity-75 text-lg leading-relaxed">
              Search published artworks, verified artist portfolios, and galleries across the
              platform.
            </p>
          </div>
          <Link href="/auctions" className="btn btn-line">
            Live auctions
          </Link>
        </div>
      </section>

      <section className="glass glow-border rounded-3xl border rule p-5 md:p-7 space-y-5">
        <form onSubmit={handleSearchSubmit} className="flex flex-wrap gap-3">
          <div className="relative flex-1 min-w-[240px]">
            <Search
              className="w-4 h-4 opacity-55 absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none"
              aria-hidden="true"
            />
            <input
              type="search"
              value={queryInput}
              onChange={(e) => setQueryInput(e.target.value)}
              placeholder="Search titles, mediums, artists, galleries, or tags…"
              className="w-full rounded-full border rule bg-transparent pl-11 pr-4 py-3 outline-none focus:border-accent"
            />
          </div>
          <button type="submit" className="btn btn-ink">
            Search
          </button>
          <button
            type="button"
            onClick={() => setShowFilters((prev) => !prev)}
            className={showFilters || hasActiveFilters ? "btn btn-ink inline-flex items-center gap-2" : "btn btn-line inline-flex items-center gap-2"}
          >
            <SlidersHorizontal className="w-4 h-4" aria-hidden="true" />
            Filters
          </button>
        </form>

        <div className="flex flex-wrap items-center justify-between gap-4 border-t rule pt-4">
          <div className="flex flex-wrap gap-2" role="tablist" aria-label="Content type">
            {(["ALL", "ARTWORK", "ARTIST", "INSTITUTION"] as TypeFilter[]).map((option) => (
              <button
                key={option}
                type="button"
                role="tab"
                aria-selected={type === option}
                onClick={() => handleTypeChange(option)}
                className={type === option ? "btn btn-ink" : "btn btn-line"}
              >
                {option === "ALL"
                  ? "All"
                  : option === "ARTWORK"
                    ? "Artworks"
                    : option === "ARTIST"
                      ? "Artists"
                      : "Institutions"}
              </button>
            ))}
          </div>

          <label className="flex items-center gap-2 text-sm">
            <span className="label opacity-65">Sort</span>
            <select
              value={effectiveSort}
              onChange={(e) => {
                setIsLoading(true);
                setSort(e.target.value as DiscoverySearchSort);
                setPage(0);
              }}
              className="rounded-full border rule bg-transparent px-4 py-2 outline-none focus:border-accent"
            >
              <option value="RELEVANCE">Relevance</option>
              <option value="NEWEST">Newest</option>
              <option value="OLDEST">Oldest</option>
              <option value="PRICE_ASC" disabled={type !== "ARTWORK"}>
                Price: Low → High {type !== "ARTWORK" ? "(Artworks)" : ""}
              </option>
              <option value="PRICE_DESC" disabled={type !== "ARTWORK"}>
                Price: High → Low {type !== "ARTWORK" ? "(Artworks)" : ""}
              </option>
              <option
                value="CATEGORY_ASC"
                disabled={type !== "ARTWORK" && type !== "INSTITUTION"}
              >
                Category A–Z {type !== "ARTWORK" && type !== "INSTITUTION" ? "(Art/Inst.)" : ""}
              </option>
            </select>
          </label>
        </div>

        {showFilters && (
          <div className="grid gap-4 md:grid-cols-3 lg:grid-cols-4 border-t rule pt-5">
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Medium</span>
              <input
                type="text"
                value={medium}
                onChange={(e) => {
                  setIsLoading(true);
                  setMedium(e.target.value);
                  setPage(0);
                }}
                placeholder="e.g. Oil on Linen"
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Category</span>
              <input
                type="text"
                value={category}
                onChange={(e) => {
                  setIsLoading(true);
                  setCategory(e.target.value);
                  setPage(0);
                }}
                placeholder="e.g. Painting"
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Availability</span>
              <select
                value={availability}
                onChange={(e) => {
                  setIsLoading(true);
                  setAvailability(e.target.value);
                  setPage(0);
                }}
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              >
                <option value="">Any status</option>
                {AVAILABILITY_OPTIONS.map((opt) => (
                  <option key={opt} value={opt}>
                    {opt}
                  </option>
                ))}
              </select>
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Location</span>
              <input
                type="text"
                value={location}
                onChange={(e) => {
                  setIsLoading(true);
                  setLocation(e.target.value);
                  setPage(0);
                }}
                placeholder="e.g. Addis Ababa"
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Min price (ETB)</span>
              <input
                type="number"
                min="0"
                value={minPriceEtb}
                onChange={(e) => {
                  setIsLoading(true);
                  setMinPriceEtb(e.target.value);
                  setPage(0);
                }}
                placeholder="0"
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Max price (ETB)</span>
              <input
                type="number"
                min="0"
                value={maxPriceEtb}
                onChange={(e) => {
                  setIsLoading(true);
                  setMaxPriceEtb(e.target.value);
                  setPage(0);
                }}
                placeholder="100000"
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              />
            </label>
            <label className="space-y-1.5 text-sm">
              <span className="label opacity-70">Institution type</span>
              <select
                value={institutionType}
                onChange={(e) => {
                  setIsLoading(true);
                  setInstitutionType(e.target.value);
                  setPage(0);
                }}
                className="w-full rounded-xl border rule bg-transparent px-3.5 py-2.5 outline-none focus:border-accent"
              >
                <option value="">Any type</option>
                {INSTITUTION_OPTIONS.map((opt) => (
                  <option key={opt} value={opt}>
                    {opt.replace("_", " ")}
                  </option>
                ))}
              </select>
            </label>
            <div className="flex items-end">
              <button
                type="button"
                onClick={handleResetFilters}
                className="btn btn-line w-full justify-center inline-flex items-center gap-1.5"
              >
                <X className="w-4 h-4" aria-hidden="true" />
                Reset filters
              </button>
            </div>
          </div>
        )}
      </section>

      {errorMessage && (
        <div className="rounded-2xl border border-red-400/40 bg-red-500/15 text-red-200 px-5 py-4 text-sm">
          {errorMessage}
        </div>
      )}

      {isLoading ? (
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, idx) => (
            <div key={idx} className="glass rounded-3xl border rule overflow-hidden animate-pulse">
              <div className="h-52 bg-current/10" />
              <div className="p-5 space-y-3">
                <div className="h-4 w-24 rounded bg-current/10" />
                <div className="h-6 w-3/4 rounded bg-current/10" />
                <div className="h-4 w-1/2 rounded bg-current/10" />
              </div>
            </div>
          ))}
        </div>
      ) : results && results.items.length === 0 ? (
        <div className="glass rounded-3xl border rule p-10 text-center space-y-4">
          <h2 className="font-display text-3xl">No matching results</h2>
          <p className="opacity-70 max-w-md mx-auto">
            Try broadening your search terms, switching content tabs, or clearing active filters.
          </p>
          <button type="button" onClick={handleResetFilters} className="btn btn-ink">
            Clear filters
          </button>
        </div>
      ) : (
        <>
          <div className="flex items-center justify-between text-sm opacity-70">
            <span>
              Showing {results?.items.length ?? 0} of {results?.totalElements ?? 0} result
              {results?.totalElements === 1 ? "" : "s"}
            </span>
            {results && results.totalPages > 1 && (
              <span>
                Page {results.page + 1} of {results.totalPages}
              </span>
            )}
          </div>

          <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {results?.items.map((item) => (
              <Link
                key={`${item.contentType}-${item.id}`}
                href={itemHref(item)}
                className="group glass glow-border rounded-3xl border rule overflow-hidden flex flex-col transition-transform duration-300 hover:-translate-y-1"
              >
                <div className="h-56 bg-current/[0.04] relative overflow-hidden grid place-items-center">
                  {item.imageUrl ? (
                    // eslint-disable-next-line @next/next/no-img-element
                    <img
                      src={item.imageUrl}
                      alt={item.title}
                      className="w-full h-full object-cover transition-transform duration-500 group-hover:scale-105"
                    />
                  ) : item.contentType === "ARTIST" ? (
                    <UserRound className="w-12 h-12 opacity-30" aria-hidden="true" />
                  ) : item.contentType === "INSTITUTION" ? (
                    <Building2 className="w-12 h-12 opacity-30" aria-hidden="true" />
                  ) : (
                    <Palette className="w-12 h-12 opacity-30" aria-hidden="true" />
                  )}
                  <span className="pill bg-black/60 text-white border-white/20 backdrop-blur-sm absolute top-3 left-3">
                    {item.contentType}
                  </span>
                  {item.verificationStatus === "VERIFIED" && (
                    <span className="pill bg-emerald-500/20 text-emerald-200 border-emerald-400/40 backdrop-blur-sm absolute top-3 right-3 inline-flex items-center gap-1">
                      <BadgeCheck className="w-3.5 h-3.5" aria-hidden="true" />
                      Verified
                    </span>
                  )}
                </div>

                <div className="p-5 flex-1 flex flex-col gap-2.5">
                  <div className="flex items-start justify-between gap-3">
                    <h2 className="font-display text-2xl leading-tight group-hover:text-accent transition-colors">
                      {item.title}
                    </h2>
                    {item.priceEtb != null && (
                      <span className="text-sm font-medium text-accent whitespace-nowrap">
                        {formatEtb(item.priceEtb)}
                      </span>
                    )}
                  </div>
                  {item.subtitle && <p className="text-sm opacity-75">{item.subtitle}</p>}
                  {item.snippet && (
                    <p className="text-sm opacity-65 line-clamp-2 leading-relaxed">{item.snippet}</p>
                  )}
                  <div className="mt-auto pt-3 border-t rule flex flex-wrap gap-x-4 gap-y-1 text-xs opacity-65">
                    {item.medium && <span>{item.medium}</span>}
                    {item.category && <span>{item.category}</span>}
                    {item.location && (
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="w-3 h-3" aria-hidden="true" />
                        {item.location}
                      </span>
                    )}
                    {item.institutionType && <span>{item.institutionType.replace("_", " ")}</span>}
                  </div>
                </div>
              </Link>
            ))}
          </div>

          {results && results.totalPages > 1 && (
            <div className="flex items-center justify-center gap-3 pt-4">
              <button
                type="button"
                disabled={results.page <= 0}
                onClick={() => {
                  setIsLoading(true);
                  setPage((p) => Math.max(0, p - 1));
                }}
                className="btn btn-line inline-flex items-center gap-1.5 disabled:opacity-40"
              >
                <ChevronLeft className="w-4 h-4" aria-hidden="true" />
                Previous
              </button>
              <span className="text-sm opacity-75">
                {results.page + 1} / {results.totalPages}
              </span>
              <button
                type="button"
                disabled={results.page + 1 >= results.totalPages}
                onClick={() => {
                  setIsLoading(true);
                  setPage((p) => p + 1);
                }}
                className="btn btn-line inline-flex items-center gap-1.5 disabled:opacity-40"
              >
                Next
                <ChevronRight className="w-4 h-4" aria-hidden="true" />
              </button>
            </div>
          )}
        </>
      )}
    </main>
  );
}
