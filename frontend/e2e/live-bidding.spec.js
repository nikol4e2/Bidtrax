import {test, expect} from "@playwright/test";

test("two browser context recive real-time bid update via WebScoket", async({browser}) => {
    const unique=Date.now();
    const sellerEmail=`seller-${unique}@bidtrax.com`;
    const bidderEmail=`bidder-${unique}@bidtrax.com`;


    //Seller is registering and creating auction
    const sellerContext= await browser.newContext();
    const sellerPage=await sellerContext.newPage();


    await sellerPage.goto("/auth");
    await sellerPage.getByRole("button", {name:"Need an account? Register"}).click();
    await sellerPage.getByLabel("Email").fill(sellerEmail);
    await sellerPage.getByLabel("Display Name").fill("Nikola Seller");
    await sellerPage.getByLabel("Password").fill("StrongPass123!");
    await sellerPage.getByRole("button", {name:"Register"}).click();


    await expect(sellerPage.locator('.user-pill')).toHaveText('Nikola Seller');

    await sellerPage.getByRole("link",{name: "+ New Auction"}).click();
    await sellerPage.getByLabel("Title").fill(`Vintage Synth ${unique}`);
    await sellerPage.getByLabel("Description").fill(`Analog synthesizer in mint condition`);
    await sellerPage.getByLabel('Starting Price ($)').fill('100.00');
    await sellerPage.getByRole('button', { name: 'Publish Auction' }).click();

    await expect(sellerPage.getByRole('heading', { name: `Vintage Synth ${unique}` })).toBeVisible();
    const auctionUrl = sellerPage.url();



    //Buyer is registering and places bid
    const bidderContext=await browser.newContext();
    const bidderPage=await bidderContext.newPage();

    await bidderPage.goto("/auth");
    await bidderPage.getByRole('button', { name: 'Need an account? Register' }).click();
    await bidderPage.getByLabel('Email').fill(bidderEmail);
    await bidderPage.getByLabel('Display Name').fill('Nikola Bidder');
    await bidderPage.getByLabel('Password').fill('StrongPass123!');
    await bidderPage.getByRole('button', { name: 'Register' }).click();

    await expect(bidderPage.locator('.user-pill')).toHaveText('Nikola Bidder');
    await bidderPage.goto(auctionUrl);
    await expect(bidderPage.getByText('Live STOMP')).toBeVisible();

    await bidderPage.locator('input[type="number"]').fill('125.00');
    await bidderPage.getByRole('button', { name: 'Place Bid' }).click();

    //Check
    await expect(sellerPage.locator('.price-lg')).toHaveText('$125.00');
    await expect(sellerPage.getByText('Nikola Bidder')).toBeVisible();

    await sellerContext.close();
    await bidderContext.close();

} )