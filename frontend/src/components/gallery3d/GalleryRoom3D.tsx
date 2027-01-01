"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import * as THREE from "three";

interface GalleryRoom3DProps {
  exhibitionId: string;
  works: Array<{ id: string; title: string; artistName: string; imageUrl: string; medium: string }>;
}

function hasWebGLSupport(): boolean {
  if (typeof window === "undefined") return true;
  try {
    const canvas = document.createElement("canvas");
    return Boolean(window.WebGLRenderingContext && (canvas.getContext("webgl") || canvas.getContext("experimental-webgl")));
  } catch {
    return false;
  }
}

export default function GalleryRoom3D({ exhibitionId, works }: GalleryRoom3DProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [webglError] = useState(() => !hasWebGLSupport());

  useEffect(() => {
    if (webglError) return;
    const container = containerRef.current;
    if (!container) return;

    const renderer = new THREE.WebGLRenderer({ antialias: true });

    const scene = new THREE.Scene();
    scene.background = new THREE.Color("#0d0c10");
    scene.fog = new THREE.FogExp2("#0d0c10", 0.03);

    const camera = new THREE.PerspectiveCamera(
      60,
      container.clientWidth / Math.max(container.clientHeight, 1),
      0.1,
      100,
    );
    camera.position.set(0, 1.65, 9);

    renderer.setSize(container.clientWidth, container.clientHeight);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    container.appendChild(renderer.domElement);

    const ambient = new THREE.AmbientLight(0xffffff, 0.85);
    scene.add(ambient);
    const keyLight = new THREE.PointLight(0xffeed0, 18, 30);
    keyLight.position.set(0, 4.2, 0);
    scene.add(keyLight);

    // Gallery floor & walls
    const floor = new THREE.Mesh(
      new THREE.PlaneGeometry(14, 24),
      new THREE.MeshStandardMaterial({ color: "#1d1a16", roughness: 0.75 }),
    );
    floor.rotation.x = -Math.PI / 2;
    scene.add(floor);

    const wallMat = new THREE.MeshStandardMaterial({ color: "#151419", roughness: 0.9 });
    const backWall = new THREE.Mesh(new THREE.PlaneGeometry(14, 5), wallMat);
    backWall.position.set(0, 2.5, -10);
    scene.add(backWall);

    const loader = new THREE.TextureLoader();
    works.forEach((work, idx) => {
      const tex = loader.load(work.imageUrl);
      tex.colorSpace = THREE.SRGBColorSpace;
      const frame = new THREE.Mesh(
        new THREE.BoxGeometry(2.1, 2.6, 0.08),
        new THREE.MeshStandardMaterial({ color: "#d4af37", metalness: 0.4, roughness: 0.4 }),
      );
      const art = new THREE.Mesh(
        new THREE.PlaneGeometry(1.85, 2.35),
        new THREE.MeshBasicMaterial({ map: tex }),
      );
      art.position.z = 0.05;
      frame.add(art);
      const col = idx - (works.length - 1) / 2;
      frame.position.set(col * 2.5, 2.0, -9.85);
      scene.add(frame);
    });

    let yaw = 0;
    let dragging = false;
    let lastX = 0;
    const keys = new Set<string>();

    const onDown = (e: PointerEvent) => {
      dragging = true;
      lastX = e.clientX;
    };
    const onMove = (e: PointerEvent) => {
      if (!dragging) return;
      yaw -= (e.clientX - lastX) * 0.004;
      lastX = e.clientX;
    };
    const onUp = () => {
      dragging = false;
    };
    const onKeyDown = (e: KeyboardEvent) => keys.add(e.key.toLowerCase());
    const onKeyUp = (e: KeyboardEvent) => keys.delete(e.key.toLowerCase());
    const onResize = () => {
      if (!container) return;
      camera.aspect = container.clientWidth / Math.max(container.clientHeight, 1);
      camera.updateProjectionMatrix();
      renderer.setSize(container.clientWidth, container.clientHeight);
    };

    const dom = renderer.domElement;
    dom.addEventListener("pointerdown", onDown);
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("keyup", onKeyUp);
    window.addEventListener("resize", onResize);

    let raf = 0;
    const tick = () => {
      const speed = 0.08;
      if (keys.has("w") || keys.has("arrowup")) {
        camera.position.x -= Math.sin(yaw) * speed;
        camera.position.z -= Math.cos(yaw) * speed;
      }
      if (keys.has("s") || keys.has("arrowdown")) {
        camera.position.x += Math.sin(yaw) * speed;
        camera.position.z += Math.cos(yaw) * speed;
      }
      if (keys.has("a") || keys.has("arrowleft")) yaw += 0.025;
      if (keys.has("d") || keys.has("arrowright")) yaw -= 0.025;
      camera.position.x = THREE.MathUtils.clamp(camera.position.x, -5.5, 5.5);
      camera.position.z = THREE.MathUtils.clamp(camera.position.z, -7.5, 10);
      camera.rotation.y = yaw;
      renderer.render(scene, camera);
      raf = requestAnimationFrame(tick);
    };
    tick();

    return () => {
      cancelAnimationFrame(raf);
      dom.removeEventListener("pointerdown", onDown);
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("keyup", onKeyUp);
      window.removeEventListener("resize", onResize);
      renderer.dispose();
      dom.remove();
    };
  }, [webglError, works]);

  if (webglError) {
    return (
      <div className="fixed inset-0 grid place-items-center bg-paper text-ink p-8 text-center">
        <div>
          <p className="font-display text-3xl">Your browser cannot render WebGL 3D here.</p>
          <Link href={`/exhibitions/${exhibitionId}`} className="btn btn-ink mt-6">
            View 2D Exhibition
          </Link>
        </div>
      </div>
    );
  }

  return (
    <main className="fixed inset-0 overflow-hidden select-none bg-[#0d0c10] text-white">
      <div ref={containerRef} className="absolute inset-0" />
      <div className="absolute top-4 inset-x-4 flex justify-between items-start pointer-events-none">
        <div className="pointer-events-auto glass rounded-2xl px-5 py-3">
          <Link href={`/exhibitions/${exhibitionId}`} className="text-xs opacity-70 hover:opacity-100">
            ← Back to exhibition
          </Link>
          <h1 className="font-display text-2xl mt-0.5">Virtual Exhibition Room ({exhibitionId})</h1>
          <p className="text-xs opacity-70">Drag to look · W / S or Arrow keys to walk</p>
        </div>
      </div>
      {works.length === 0 ? (
        <div className="absolute inset-0 grid place-items-center pointer-events-none">
          <p className="glass rounded-2xl px-6 py-4 text-sm">No artworks have been selected for this exhibition yet.</p>
        </div>
      ) : null}
    </main>
  );
}
